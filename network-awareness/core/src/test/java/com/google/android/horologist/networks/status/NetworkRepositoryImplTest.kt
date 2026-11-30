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

package com.google.android.horologist.networks.status

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.horologist.networks.data.NetworkType
import com.google.android.horologist.networks.data.id
import com.google.android.horologist.networks.request.FailingConnectivityManager
import com.google.android.horologist.networks.request.UnregisterFailingConnectivityManager
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.TestScope
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NetworkRepositoryImplTest {
  private val connectivityManager =
    ApplicationProvider.getApplicationContext<Context>()
      .getSystemService(ConnectivityManager::class.java)
  private val shadowConnectivityManager = shadowOf(connectivityManager)
  private val testScope = TestScope()

  @Test
  fun tracksCallbackNetworksAndClosesSafely() {
    val repository = NetworkRepositoryImpl(connectivityManager, testScope)
    val callback = shadowConnectivityManager.networkCallbacks.first()

    val wifiNetwork: Network = ShadowNetwork.newInstance(42)
    val capabilities = ShadowNetworkCapabilities.newInstance()
    shadowOf(capabilities).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
    shadowConnectivityManager.setNetworkCapabilities(wifiNetwork, capabilities)

    callback.onAvailable(wifiNetwork)
    callback.onCapabilitiesChanged(wifiNetwork, capabilities)

    val available = repository.networkStatus.value.networks.find { it.id == wifiNetwork.id }
    assertThat(available?.networkInfo?.type).isEqualTo(NetworkType.Wifi)

    callback.onLost(wifiNetwork)
    assertThat(repository.networkStatus.value.networks.find { it.id == wifiNetwork.id }).isNull()

    repository.close()
    repository.close()
  }

  @Test
  @Config(shadows = [FailingConnectivityManager::class])
  fun catchesRegistrationFailureAndCloseIsSafe() {
    val repository = NetworkRepositoryImpl(connectivityManager, testScope)

    assertThat(repository.networkStatus.value.networks).isEmpty()

    repository.close()
  }

  @Test
  @Config(shadows = [UnregisterFailingConnectivityManager::class])
  fun closeCatchesIllegalArgumentExceptionFromUnregister() {
    val repository = NetworkRepositoryImpl(connectivityManager, testScope)

    repository.close()
  }
}
