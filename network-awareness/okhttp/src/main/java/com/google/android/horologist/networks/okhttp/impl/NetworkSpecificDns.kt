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

package com.google.android.horologist.networks.okhttp.impl

import android.net.DnsResolver
import android.net.Network
import android.os.Build
import androidx.annotation.RequiresApi
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import okhttp3.Dns

/**
 * [Dns] implementation pinned to a specific Android [Network], using [DnsResolver] on API 29+
 * (matching OkHttp's Android network pinning pattern) and [Network.getAllByName] on API 26-28.
 */
@ExperimentalHorologistApi
internal class NetworkSpecificDns(private val network: Network) : Dns {
  override fun lookup(hostname: String): List<InetAddress> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      lookupApi29(hostname)
    } else {
      network.getAllByName(hostname).toList()
    }
  }

  @RequiresApi(Build.VERSION_CODES.Q)
  private fun lookupApi29(hostname: String): List<InetAddress> {
    val result = CompletableFuture<List<InetAddress>>()

    @Suppress("DEPRECATION")
    DnsResolver.getInstance()
      .query(
        network,
        hostname,
        DnsResolver.FLAG_EMPTY,
        { it.run() },
        null,
        object : DnsResolver.Callback<List<InetAddress>> {
          override fun onAnswer(answer: List<InetAddress>, rcode: Int) {
            if (answer.isEmpty()) {
              result.completeExceptionally(
                UnknownHostException("No addresses for $hostname (rcode=$rcode)")
              )
            } else {
              result.complete(answer)
            }
          }

          override fun onError(error: DnsResolver.DnsException) {
            result.completeExceptionally(
              UnknownHostException(error.message ?: "DNS error for $hostname").apply {
                initCause(error)
              }
            )
          }
        },
      )

    return try {
      result.get()
    } catch (e: ExecutionException) {
      throw (e.cause as? UnknownHostException)
        ?: UnknownHostException(e.message ?: "DNS error for $hostname").apply {
          initCause(e.cause ?: e)
        }
    } catch (e: InterruptedException) {
      Thread.currentThread().interrupt()
      throw UnknownHostException("Interrupted while resolving $hostname").apply { initCause(e) }
    }
  }
}
