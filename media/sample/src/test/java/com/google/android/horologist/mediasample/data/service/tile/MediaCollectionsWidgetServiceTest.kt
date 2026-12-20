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

package com.google.android.horologist.mediasample.data.service.tile

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.WidgetInstanceId
import androidx.test.core.app.ApplicationProvider
import com.google.android.horologist.images.coil.FakeImageLoader
import com.google.android.horologist.media.model.Playlist
import com.google.android.horologist.media.repository.PlaylistRepository
import com.google.android.horologist.mediasample.R
import com.google.android.horologist.mediasample.work.BaseAppTest
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.robolectric.Robolectric

@HiltAndroidTest
class MediaCollectionsWidgetServiceTest : BaseAppTest() {

  @Test
  fun createsAndBindsWidgetService() {
    val controller = Robolectric.buildService(MediaCollectionsWidgetService::class.java).create()
    val service = controller.get()

    assertThat(service.widget).isInstanceOf(MediaCollectionsWidget::class.java)
    assertThat(service.onBind(Intent(GlanceWearWidgetService.ACTION_BIND_WIDGET_PROVIDER)))
      .isNotNull()

    controller.destroy()
  }

  @SuppressLint("RestrictedApi")
  @Test
  fun provideWidgetDataWithEmptyPlaylistsSerializesRemoteComposeDocument() = runTest {
    val controller = Robolectric.buildService(MediaCollectionsWidgetService::class.java).create()
    val service = controller.get()
    val widget = service.widget

    for (containerType in
      listOf(ContainerInfo.CONTAINER_TYPE_SMALL, ContainerInfo.CONTAINER_TYPE_LARGE)) {
      val params =
        WearWidgetParams(
          instanceId = WidgetInstanceId(namespace = "test", id = 1),
          containerType = containerType,
          widthDp = 220f,
          heightDp = 120f,
          horizontalPaddingDp = 8f,
          verticalPaddingDp = 8f,
          cornerRadiusDp = 16f,
        )
      val data = widget.provideWidgetData(service, params)
      val rawContent = data.captureRawContent(service, params)
      assertThat(rawContent.rcDocument).isNotNull()
      assertThat(rawContent.rcDocument).isNotEmpty()
    }

    controller.destroy()
  }

  @SuppressLint("RestrictedApi")
  @Test
  fun provideWidgetDataWithPlaylistsSerializesRemoteComposeDocument() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeRepository =
      object : PlaylistRepository {
        override suspend fun get(playlistId: String): Playlist? = null

        override fun getAll(): Flow<List<Playlist>> =
          flowOf(
            listOf(
              Playlist(
                id = "s1",
                name = "Kyoto Songs",
                artworkUri = "${FakeImageLoader.TestUriPrefix}${R.drawable.kyoto}",
                mediaList = emptyList(),
              ),
              Playlist(
                id = "c2",
                name = "Jazz & Blues",
                artworkUri = "${FakeImageLoader.TestUriPrefix}${R.drawable.art}",
                mediaList = emptyList(),
              ),
            ),
          )

        override fun getAllDownloaded(): Flow<List<Playlist>> = flowOf(emptyList())
      }

    val widget =
      MediaCollectionsWidget(
        playlistRepository = fakeRepository,
        imageLoader = FakeImageLoader.Resources,
      )

    for (containerType in
      listOf(ContainerInfo.CONTAINER_TYPE_SMALL, ContainerInfo.CONTAINER_TYPE_LARGE)) {
      val params =
        WearWidgetParams(
          instanceId = WidgetInstanceId(namespace = "test", id = 1),
          containerType = containerType,
          widthDp = 220f,
          heightDp = 120f,
          horizontalPaddingDp = 8f,
          verticalPaddingDp = 8f,
          cornerRadiusDp = 16f,
        )
      val data = widget.provideWidgetData(context, params)
      val rawContent = data.captureRawContent(context, params)
      assertThat(rawContent.rcDocument).isNotNull()
      assertThat(rawContent.rcDocument).isNotEmpty()
    }
  }
}
