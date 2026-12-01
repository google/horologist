/*
 * Copyright 2022 The Android Open Source Project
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

@file:OptIn(ExperimentalCoroutinesApi::class)
@file:Suppress("DEPRECATION")

package com.google.android.horologist.networks.rules

import android.net.Network
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.horologist.networks.data.InMemoryDataRequestRepository
import com.google.android.horologist.networks.data.NetworkInfo
import com.google.android.horologist.networks.data.NetworkStatus
import com.google.android.horologist.networks.data.NetworkType
import com.google.android.horologist.networks.data.NetworkType.BT
import com.google.android.horologist.networks.data.RequestType
import com.google.android.horologist.networks.data.RequestType.MediaRequest.Companion.DownloadRequest
import com.google.android.horologist.networks.data.RequestType.MediaRequest.MediaRequestType.Download
import com.google.android.horologist.networks.data.Status
import com.google.android.horologist.networks.highbandwidth.StandardHighBandwidthNetworkMediator
import com.google.android.horologist.networks.okhttp.NetworkSelectingCallFactory
import com.google.android.horologist.networks.okhttp.NetworkSelectingInterceptor
import com.google.android.horologist.networks.okhttp.highBandwidthConnectionLease
import com.google.android.horologist.networks.okhttp.impl.FailedCall
import com.google.android.horologist.networks.okhttp.impl.RequestTypeHolder.Companion.requestType
import com.google.android.horologist.networks.okhttp.networkInfo
import com.google.android.horologist.networks.request.HighBandwidthRequest
import com.google.android.horologist.networks.rules.helpers.ConfigurableNetworkingRules
import com.google.android.horologist.networks.rules.helpers.DeadEndInterceptor
import com.google.android.horologist.networks.rules.helpers.TestLogger
import com.google.android.horologist.networks.testdoubles.FakeNetworkRepository
import com.google.android.horologist.networks.testdoubles.FakeNetworkRequester
import com.google.common.truth.Truth.assertThat
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.android.AndroidDns
import okhttp3.coroutines.executeAsync
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetwork

@Config(sdk = [35])
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NetworkSelectingCallFactoryTest {
  private val testScope = TestScope()
  private val networkRepository = FakeNetworkRepository()
  private val logger = TestLogger()
  private val networkingRules = ConfigurableNetworkingRules()
  private val networkRequester = FakeNetworkRequester(networkRepository)
  private val highBandwidthRequester =
    StandardHighBandwidthNetworkMediator(logger, networkRequester, testScope, 3.seconds)
  private val dataRequestRepository = InMemoryDataRequestRepository()

  private val networkingRulesEngine =
    NetworkingRulesEngine(
      networkRepository = networkRepository,
      logger = logger,
      networkingRules = networkingRules,
    )

  private val server = MockWebServer()

  private val rootClient = OkHttpClient.Builder().build()

  private val callFactory =
    NetworkSelectingCallFactory(
      networkingRulesEngine = networkingRulesEngine,
      highBandwidthNetworkMediator = highBandwidthRequester,
      dataRequestRepository = dataRequestRepository,
      rootClient = rootClient,
      networkRepository = networkRepository,
      coroutineScope = testScope,
      timeout = 1.seconds,
      logger = logger,
    )

  @Before
  fun setUp() {
    server.start()
  }

  @After
  fun tearDown() {
    server.shutdown()
  }

  @Test
  fun normalConnectionForImages() {
    server.enqueue(MockResponse().setResponseCode(200))

    val request =
      Request.Builder().url(server.url("/image.png")).requestType(RequestType.ImageRequest).build()

    callFactory.newCall(request).execute().close()

    val networkType = request.networkInfo

    assertThat(networkType?.type).isEqualTo(BT)
  }

  @Test
  fun executeSucceedsOnHighBandwidthCalls() = runTest {
    server.enqueue(MockResponse().setResponseCode(200))
    networkingRules.preferredNetworks[RequestType.MediaRequest(Download)] = NetworkType.Wifi
    networkingRules.highBandwidthTypes[RequestType.MediaRequest(Download)] = true
    networkRequester.supportedNetworks = listOf(NetworkType.Wifi)

    val request =
      Request.Builder()
        .url(server.url("/music.mp3"))
        .requestType(RequestType.MediaRequest(Download))
        .build()

    val response = callFactory.newCall(request).execute()
    response.close()

    assertThat(request.networkInfo?.type).isEqualTo(NetworkType.Wifi)

    testScope.advanceUntilIdle()
    assertThat(highBandwidthRequester.pinned.first()).isEmpty()
  }

  @Test
  fun enqueueNormalConnectionForImages() = runTest {
    server.enqueue(MockResponse().setResponseCode(200))

    val request =
      Request.Builder().url(server.url("/image.png")).requestType(RequestType.ImageRequest).build()

    callFactory.newCall(request).executeAsync().close()

    val networkType = request.networkInfo

    assertThat(networkType?.type).isEqualTo(BT)
  }

  @Test
  fun enqueueRequestHighBandwidthForDownloads() = runTest {
    server.enqueue(MockResponse().setResponseCode(200))
    networkingRules.preferredNetworks[RequestType.MediaRequest(Download)] = NetworkType.Wifi
    networkingRules.highBandwidthTypes[RequestType.MediaRequest(Download)] = true
    networkRequester.supportedNetworks = listOf(NetworkType.Wifi)

    val request =
      Request.Builder()
        .url(server.url("/music.mp3"))
        .requestType(RequestType.MediaRequest(Download))
        .build()

    val response = callFactory.newCall(request).executeAsync()
    response.close()

    val networkType = request.networkInfo

    assertThat(networkType?.type).isEqualTo(NetworkType.Wifi)

    testScope.advanceUntilIdle()
    assertThat(highBandwidthRequester.pinned.first()).isEmpty()
  }

  @Test
  fun enqueueRequestHighBandwidthForDownloadsButFails(): Unit = runTest {
    networkingRules.preferredNetworks[DownloadRequest] = NetworkType.Wifi
    networkingRules.highBandwidthTypes[DownloadRequest] = true
    networkingRules.validRequests[Pair(DownloadRequest, BT)] = false
    networkRequester.supportedNetworks = listOf()

    val request =
      Request.Builder()
        .url("https://example.org/music.mp3")
        .requestType(RequestType.MediaRequest(Download))
        .build()

    val result = runCatching { callFactory.newCall(request).executeAsync() }

    assertThat(result.isFailure).isTrue()
    val throwable = result.exceptionOrNull()
    assertThat(throwable).isInstanceOf(IOException::class.java)
    assertThat(throwable).hasMessageThat().isEqualTo("Unable to use BT for media-download")

    testScope.advanceUntilIdle()
    assertThat(highBandwidthRequester.pinned.first()).isEmpty()
  }

  @Test
  fun failedCallClosesHighBandwidthLease(): Unit = runTest {
    val lease = highBandwidthRequester.requestHighBandwidthNetwork(HighBandwidthRequest.Wifi)
    testScope.advanceUntilIdle()
    assertThat(highBandwidthRequester.pinned.first()).containsExactly(NetworkType.Wifi)

    val request =
      Request.Builder()
        .url("https://example.org/music.mp3")
        .requestType(DownloadRequest)
        .build()
        .apply { highBandwidthConnectionLease = lease }

    var failure: IOException? = null
    FailedCall(callFactory, request, "No suitable network")
      .enqueue(
        object : Callback {
          override fun onFailure(call: Call, e: IOException) {
            failure = e
          }

          override fun onResponse(call: Call, response: Response) {
            error("Unexpected response")
          }
        }
      )

    assertThat(failure).hasMessageThat().isEqualTo("No suitable network")
    testScope.advanceUntilIdle()
    assertThat(highBandwidthRequester.pinned.first()).isEmpty()
  }

  @Test
  fun interceptorOverridesChainSocketFactoryDnsAndConnectionPool(): Unit = runTest {
    val wifiAndroidNetwork: Network = ShadowNetwork.newInstance(101)
    val btAndroidNetwork: Network = ShadowNetwork.newInstance(102)
    val wifiStatus =
      NetworkStatus(
        id = "wifi-101",
        status = Status.Available,
        networkInfo = NetworkInfo.Wifi("wifi-101"),
        addresses = emptyList(),
        capabilities = null,
        linkProperties = null,
        bindSocket = {},
        network = wifiAndroidNetwork,
      )
    val btStatus =
      NetworkStatus(
        id = "bt-102",
        status = Status.Available,
        networkInfo = NetworkInfo.Bluetooth("bt-102"),
        addresses = emptyList(),
        capabilities = null,
        linkProperties = null,
        bindSocket = {},
        network = btAndroidNetwork,
      )
    networkRepository.setDefaultNetworks(listOf(btStatus, wifiStatus))
    networkingRules.preferredNetworks[DownloadRequest] = NetworkType.Wifi
    networkingRules.highBandwidthTypes[DownloadRequest] = true
    networkRequester.supportedNetworks = listOf(NetworkType.Wifi)

    var observedSocketFactory: SocketFactory? = null
    var observedDns: Dns? = null
    val observedPools = mutableListOf<ConnectionPool>()

    val client =
      OkHttpClient.Builder()
        .addInterceptor(
          NetworkSelectingInterceptor(
            networkingRulesEngine = networkingRulesEngine,
            highBandwidthNetworkMediator = highBandwidthRequester,
            networkRepository = networkRepository,
            timeout = 1.seconds,
          )
        )
        .addInterceptor { chain ->
          observedSocketFactory = chain.socketFactory
          observedDns = chain.dns
          observedPools.add(chain.connectionPool)
          DeadEndInterceptor.intercept(chain)
        }
        .build()

    val wifiRequest =
      Request.Builder().url("https://example.org/music.mp3").requestType(DownloadRequest).build()
    client.newCall(wifiRequest).execute().close()

    assertThat(observedSocketFactory).isSameInstanceAs(wifiAndroidNetwork.socketFactory)
    assertThat(observedDns).isInstanceOf(AndroidDns::class.java)

    val btRequest =
      Request.Builder()
        .url("https://example.org/image.png")
        .requestType(RequestType.ImageRequest)
        .build()
    client.newCall(btRequest).execute().close()

    assertThat(observedSocketFactory).isSameInstanceAs(btAndroidNetwork.socketFactory)
    assertThat(observedPools).hasSize(2)
    assertThat(observedPools[0]).isNotSameInstanceAs(observedPools[1])

    // Second request on the same network reuses its ConnectionPool
    client.newCall(btRequest).execute().close()
    assertThat(observedPools[2]).isSameInstanceAs(observedPools[1])

    testScope.advanceUntilIdle()
    assertThat(highBandwidthRequester.pinned.first()).isEmpty()
  }

  @Test
  fun cancelHighBandwidthCallWhileAwaitingGrantClosesLease(): Unit = runTest {
    networkingRules.preferredNetworks[DownloadRequest] = NetworkType.Wifi
    networkingRules.highBandwidthTypes[DownloadRequest] = true
    networkRequester.supportedNetworks = listOf()

    val longTimeoutFactory =
      NetworkSelectingCallFactory(
        networkingRulesEngine = networkingRulesEngine,
        highBandwidthNetworkMediator = highBandwidthRequester,
        dataRequestRepository = dataRequestRepository,
        rootClient = rootClient,
        networkRepository = networkRepository,
        coroutineScope = testScope,
        timeout = 15.seconds,
        logger = logger,
      )

    val request =
      Request.Builder().url("https://example.org/music.mp3").requestType(DownloadRequest).build()
    val call = longTimeoutFactory.newCall(request)

    val failureLatch = CountDownLatch(1)
    var failure: IOException? = null
    call.enqueue(
      object : Callback {
        override fun onFailure(call: Call, e: IOException) {
          failure = e
          failureLatch.countDown()
        }

        override fun onResponse(call: Call, response: Response) {
          error("Unexpected response")
        }
      }
    )

    // Give the dispatcher thread a moment to enter awaitGranted, then cancel promptly
    Thread.sleep(100)
    call.cancel()

    assertThat(failureLatch.await(2, TimeUnit.SECONDS)).isTrue()
    assertThat(failure).isInstanceOf(IOException::class.java)

    testScope.advanceUntilIdle()
    assertThat(highBandwidthRequester.pinned.first()).isEmpty()
  }
}
