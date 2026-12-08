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

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import coil.ImageLoader
import com.google.android.horologist.media.model.Media
import com.google.android.horologist.media.model.Playlist
import com.google.android.horologist.media.repository.PlaylistRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class MediaCollectionsTileServiceTest {

  private val deviceParameters =
    DeviceParameters.Builder()
      .setScreenWidthDp(192)
      .setScreenHeightDp(192)
      .setScreenDensity(2f)
      .build()

  private val tileRequest = TileRequest.Builder().setDeviceConfiguration(deviceParameters).build()

  private val resourcesRequest =
    ResourcesRequest.Builder()
      .setDeviceConfiguration(deviceParameters)
      .setVersion("0")
      .build()

  @Test
  fun tileRequestWithEmptyPlaylistsReturnsEmptyTile() = runTest {
    val service = createService(emptyList())

    val tile = service.tileRequest(tileRequest)

    assertThat(tile.tileTimeline?.timelineEntries).hasSize(1)
  }

  @Test
  fun tileRequestWithEmptyMediaListReturnsEmptyTile() = runTest {
    val service =
      createService(
        listOf(Playlist(id = "p1", name = "Empty Playlist", mediaList = emptyList()))
      )

    val tile = service.tileRequest(tileRequest)

    assertThat(tile.tileTimeline?.timelineEntries).hasSize(1)
  }

  @Test
  fun resourcesRequestWithEmptyPlaylistsReturnsResources() = runTest {
    val service = createService(emptyList())

    val resources = service.resourcesRequest(resourcesRequest)

    assertThat(resources.idToImageMapping).isEmpty()
  }

  @Test
  fun tileRequestWithPlaylistsReturnsPopulatedTile() = runTest {
    val song = Media(id = "s1", uri = "https://example.com/1", title = "Song 1", artist = "Artist")
    val service =
      createService(
        listOf(
          Playlist(id = "p1", name = "Favorites", mediaList = listOf(song)),
          Playlist(id = "p2", name = "Podcasts", mediaList = listOf(song)),
        )
      )

    val tile = service.tileRequest(tileRequest)

    assertThat(tile.tileTimeline?.timelineEntries).hasSize(1)
  }

  private fun createService(playlists: List<Playlist>): MediaCollectionsTileService {
    val service = Robolectric.buildService(MediaCollectionsTileService::class.java).get()
    service.playlistRepository = FakePlaylistRepository(playlists)
    service.imageLoader = ImageLoader(ApplicationProvider.getApplicationContext<Context>())
    return service
  }

  private class FakePlaylistRepository(private val playlists: List<Playlist>) : PlaylistRepository {
    override suspend fun get(playlistId: String): Playlist? =
      playlists.firstOrNull { it.id == playlistId }

    override fun getAll(): Flow<List<Playlist>> = flowOf(playlists)

    override fun getAllDownloaded(): Flow<List<Playlist>> = flowOf(playlists)
  }
}
