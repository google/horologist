/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.android.horologist.networks.okhttp

import android.net.Network
import android.os.Build
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.networks.data.NetworkStatus
import com.google.android.horologist.networks.data.RequestType
import com.google.android.horologist.networks.highbandwidth.HighBandwidthConnectionLease
import com.google.android.horologist.networks.highbandwidth.HighBandwidthNetworkMediator
import com.google.android.horologist.networks.okhttp.impl.NetworkSpecificSocketFactory
import com.google.android.horologist.networks.okhttp.impl.RequestTypeHolder.Companion.withDefaultRequestType
import com.google.android.horologist.networks.request.HighBandwidthRequest
import com.google.android.horologist.networks.rules.Fail
import com.google.android.horologist.networks.rules.NetworkingRulesEngine
import com.google.android.horologist.networks.status.NetworkRepository
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.net.SocketFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.android.AndroidDns

/**
 * Application [Interceptor] that applies [NetworkingRulesEngine] using OkHttp 5's
 * [Interceptor.Chain] configuration APIs (`withConnectionPool`, `withSocketFactory`, and
 * `withDns`).
 *
 * For high-bandwidth requests, acquires a [HighBandwidthConnectionLease] via
 * [highBandwidthNetworkMediator], awaits grant up to [timeout] (cancelling promptly if the call is
 * canceled), and closes the lease when the call finishes, fails, or is canceled.
 */
@ExperimentalHorologistApi
public class NetworkSelectingInterceptor(
  private val networkingRulesEngine: NetworkingRulesEngine,
  private val highBandwidthNetworkMediator: HighBandwidthNetworkMediator,
  private val networkRepository: NetworkRepository,
  private val timeout: Duration = 15.seconds,
) : Interceptor {
  private val networkResources: ConcurrentHashMap<String, NetworkResources> = ConcurrentHashMap()

  private class NetworkResources(
    val connectionPool: ConnectionPool,
    val socketFactory: SocketFactory,
    val dns: Dns?,
  )

  override fun intercept(chain: Interceptor.Chain): Response {
    val request = chain.request().withDefaultRequestType(RequestType.UnknownRequest)
    val requestType = request.requestType
    val call = chain.call()

    val lease =
      if (networkingRulesEngine.isHighBandwidthRequest(requestType)) {
        if (call.isCanceled()) {
          throw IOException("Canceled")
        }

        val types =
          HighBandwidthRequest.from(networkingRulesEngine.supportedTypes(requestType))
            .copy(url = request.url.toString())

        val token = highBandwidthNetworkMediator.requestHighBandwidthNetwork(request = types)
        request.highBandwidthConnectionLease = token

        call.addEventListener(
          object : EventListener() {
            override fun callEnd(call: Call) {
              token.close()
            }

            override fun callFailed(call: Call, ioe: IOException) {
              token.close()
            }

            override fun canceled(call: Call) {
              token.close()
            }
          },
        )

        try {
          awaitLeaseGranted(call, token)
        } catch (t: Throwable) {
          token.close()
          throw t
        }

        if (call.isCanceled()) {
          token.close()
          throw IOException("Canceled")
        }

        token
      } else {
        null
      }

    val networkStatus = networkingRulesEngine.preferredNetwork(requestType)
    if (networkStatus == null) {
      lease?.close()
      val networks = networkRepository.networkStatus.value.networks.map { it.networkInfo.type }
      throw IOException("No suitable network for $requestType in $networks")
    }

    val requestCheck =
      networkingRulesEngine.checkValidRequest(requestType, networkStatus.networkInfo)
    if (requestCheck is Fail) {
      lease?.close()
      throw IOException("Unable to use ${networkStatus.networkInfo.type} for $requestType")
    }

    // Record the selected network so downstream interceptors and event listeners don't have to
    // guess
    request.networkInfo = networkStatus.networkInfo

    val resources =
      networkResources.computeIfAbsent(networkStatus.id) { createNetworkResources(networkStatus) }

    var effectiveChain =
      chain.withConnectionPool(resources.connectionPool).withSocketFactory(resources.socketFactory)
    if (resources.dns != null) {
      effectiveChain = effectiveChain.withDns(resources.dns)
    }

    return try {
      effectiveChain.proceed(request)
    } catch (t: Throwable) {
      lease?.close()
      throw t
    }
  }

  private fun createNetworkResources(networkStatus: NetworkStatus): NetworkResources {
    val network = networkStatus.network
    return NetworkResources(
      connectionPool = ConnectionPool(),
      socketFactory =
        network?.socketFactory ?: NetworkSpecificSocketFactory(networkStatus = networkStatus),
      dns = network?.let(::dnsForNetwork),
    )
  }

  private fun dnsForNetwork(network: Network): Dns {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      AndroidDns(network = network)
    } else {
      Dns { hostname -> network.getAllByName(hostname).toList() }
    }
  }

  private fun awaitLeaseGranted(call: Call, lease: HighBandwidthConnectionLease) {
    runBlocking {
      val job = coroutineContext[Job]
      call.addEventListener(
        object : EventListener() {
          override fun canceled(call: Call) {
            job?.cancel()
          }
        },
      )

      if (call.isCanceled()) {
        throw IOException("Canceled")
      }

      try {
        lease.awaitGranted(timeout)
      } catch (e: CancellationException) {
        throw IOException("Canceled", e)
      }
    }
  }
}
