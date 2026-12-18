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

package com.google.android.horologist.networks.okhttp

import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.networks.data.DataRequestRepository
import com.google.android.horologist.networks.data.RequestType
import com.google.android.horologist.networks.highbandwidth.HighBandwidthNetworkMediator
import com.google.android.horologist.networks.logging.NetworkStatusLogger
import com.google.android.horologist.networks.okhttp.impl.NetworkAwareEventListenerFactory
import com.google.android.horologist.networks.okhttp.impl.RequestTypeHolder.Companion.withDefaultRequestType
import com.google.android.horologist.networks.okhttp.impl.RequestVerifyingInterceptor
import com.google.android.horologist.networks.rules.NetworkingRulesEngine
import com.google.android.horologist.networks.status.NetworkRepository
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

@Deprecated(
  message =
    "Configure OkHttpClient.Builder directly with NetworkSelectingInterceptor " +
      "(RequestVerifyingInterceptor and NetworkLoggingEventListenerFactory are optional).",
)
@ExperimentalHorologistApi
public class NetworkSelectingCallFactory(
  internal val networkingRulesEngine: NetworkingRulesEngine,
  internal val highBandwidthNetworkMediator: HighBandwidthNetworkMediator,
  private val networkRepository: NetworkRepository,
  dataRequestRepository: DataRequestRepository?,
  rootClient: OkHttpClient,
  internal val coroutineScope: CoroutineScope,
  internal val timeout: Duration = 15.seconds,
  logger: NetworkStatusLogger,
) : Call.Factory {
  private val client: OkHttpClient =
    rootClient
      .newBuilder()
      .addInterceptor(
        NetworkSelectingInterceptor(
          networkingRulesEngine = networkingRulesEngine,
          highBandwidthNetworkMediator = highBandwidthNetworkMediator,
          networkRepository = networkRepository,
          timeout = timeout,
        ),
      )
      .addNetworkInterceptor(
        RequestVerifyingInterceptor(networkingRulesEngine = networkingRulesEngine),
      )
      .eventListenerFactory(
        NetworkAwareEventListenerFactory(
          dataRequestRepository = dataRequestRepository,
          delegateEventListenerFactory = rootClient.eventListenerFactory,
          networkRepository = networkRepository,
          logger = logger,
        ),
      )
      .build()

  override fun newCall(request: Request): Call {
    val finalRequest = request.withDefaultRequestType(RequestType.UnknownRequest)
    return client.newCall(finalRequest)
  }
}
