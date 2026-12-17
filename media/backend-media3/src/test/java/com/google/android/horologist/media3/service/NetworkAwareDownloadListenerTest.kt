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

@file:OptIn(ExperimentalCoroutinesApi::class)

package com.google.android.horologist.media3.service

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.Downloader
import androidx.media3.exoplayer.offline.DownloaderFactory
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.test.core.app.ApplicationProvider
import com.google.android.horologist.media3.FakeErrorReporter
import com.google.android.horologist.networks.data.NetworkType
import com.google.android.horologist.networks.highbandwidth.HighBandwidthConnectionLease
import com.google.android.horologist.networks.highbandwidth.HighBandwidthNetworkMediator
import com.google.android.horologist.networks.logging.NetworkStatusLogger
import com.google.android.horologist.networks.request.HighBandwidthRequest
import com.google.android.horologist.networks.rules.NetworkingRules
import com.google.android.horologist.networks.rules.NetworkingRulesEngine
import com.google.android.horologist.networks.testdoubles.FakeNetworkRepository
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@SuppressLint("UnsafeOptInUsageError")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NetworkAwareDownloadListenerTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private lateinit var databaseProvider: StandaloneDatabaseProvider
  private lateinit var downloadManager: DownloadManager
  private lateinit var downloadCancelledLatch: CountDownLatch

  private val mediator = FakeHighBandwidthNetworkMediator()
  private val rulesEngine =
    NetworkingRulesEngine(
      networkRepository = FakeNetworkRepository(),
      logger = NetworkStatusLogger.InMemory(),
      networkingRules = NetworkingRules.Conservative,
    )
  private val listener =
    NetworkAwareDownloadListener(
      appEventLogger = FakeErrorReporter(),
      highBandwidthNetworkMediator = mediator,
      networkingRulesEngine = rulesEngine,
    )

  @Before
  fun setUp() {
    databaseProvider = StandaloneDatabaseProvider(context)
    downloadCancelledLatch = CountDownLatch(1)
    val downloaderFactory = DownloaderFactory {
      object : Downloader {
        override fun download(progressListener: Downloader.ProgressListener?) {
          downloadCancelledLatch.await(5, TimeUnit.SECONDS)
        }

        override fun cancel() {
          downloadCancelledLatch.countDown()
        }

        override fun remove() {}
      }
    }
    downloadManager =
      DownloadManager(context, DefaultDownloadIndex(databaseProvider), downloaderFactory)
    downloadManager.requirements = Requirements(0)
    downloadManager.addListener(listener)
    idleUntil { downloadManager.isInitialized }
  }

  @After
  fun tearDown() {
    downloadCancelledLatch.countDown()
    downloadManager.release()
    databaseProvider.close()
  }

  @Test
  fun pausesAndRemovesReleaseHighBandwidthLease() {
    val request = DownloadRequest.Builder("id1", Uri.parse("https://example.com/track.mp3")).build()
    downloadManager.addDownload(request)
    downloadManager.resumeDownloads()
    idleUntil { mediator.activeLeaseCount == 1 }

    assertThat(mediator.activeLeaseCount).isEqualTo(1)

    downloadManager.pauseDownloads()
    idleUntil { mediator.activeLeaseCount == 0 }
    assertThat(mediator.activeLeaseCount).isEqualTo(0)

    downloadCancelledLatch = CountDownLatch(1)
    downloadManager.resumeDownloads()
    idleUntil { mediator.activeLeaseCount == 1 }
    assertThat(mediator.activeLeaseCount).isEqualTo(1)

    downloadManager.removeDownload("id1")
    idleUntil { mediator.activeLeaseCount == 0 }
    assertThat(mediator.activeLeaseCount).isEqualTo(0)
  }

  @Test
  fun onDownloadRemovedReleasesLeaseDirectly() {
    val request =
      DownloadRequest.Builder("id2", Uri.parse("https://example.com/track2.mp3")).build()
    downloadManager.addDownload(request)
    downloadManager.resumeDownloads()
    idleUntil { mediator.activeLeaseCount == 1 }
    assertThat(mediator.activeLeaseCount).isEqualTo(1)

    downloadManager.removeDownload("id2")
    idleUntil { mediator.activeLeaseCount == 0 }
    assertThat(mediator.activeLeaseCount).isEqualTo(0)
    assertThat(mediator.totalCloses).isGreaterThan(0)
  }

  private fun idleUntil(condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + 5_000
    while (!condition() && System.currentTimeMillis() < deadline) {
      shadowOf(downloadManager.applicationLooper).idle()
      if (!condition()) {
        Thread.sleep(10)
      }
    }
  }

  private class FakeHighBandwidthNetworkMediator : HighBandwidthNetworkMediator {
    var activeLeaseCount = 0
      private set

    var totalCloses = 0
      private set

    override val pinned: Flow<Set<NetworkType>> = MutableStateFlow(emptySet())

    override fun requestHighBandwidthNetwork(
      request: HighBandwidthRequest,
    ): HighBandwidthConnectionLease {
      activeLeaseCount++
      return object : HighBandwidthConnectionLease {
        private var closed = false

        override suspend fun awaitGranted(timeout: Duration): Boolean = true

        override fun close() {
          if (!closed) {
            closed = true
            activeLeaseCount--
            totalCloses++
          }
        }
      }
    }
  }
}
