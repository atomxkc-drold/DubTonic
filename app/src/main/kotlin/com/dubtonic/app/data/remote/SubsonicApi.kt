package com.dubtonic.app.data.remote

import com.dubtonic.app.data.remote.dto.AlbumBody
import com.dubtonic.app.data.remote.dto.AlbumListBody
import com.dubtonic.app.data.remote.dto.ArtistBody
import com.dubtonic.app.data.remote.dto.ArtistInfoBody
import com.dubtonic.app.data.remote.dto.ArtistsBody
import com.dubtonic.app.data.remote.dto.BasicBody
import com.dubtonic.app.data.remote.dto.CreatePlaylistBody
import com.dubtonic.app.data.remote.dto.PingBody
import com.dubtonic.app.data.remote.dto.PlaylistBody
import com.dubtonic.app.data.remote.dto.PlaylistsBody
import com.dubtonic.app.data.remote.dto.MusicFoldersBody
import com.dubtonic.app.data.remote.dto.ScanStatusBody
import com.dubtonic.app.data.remote.dto.SearchBody
import com.dubtonic.app.data.remote.dto.SubsonicEnvelope
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Streaming
import retrofit2.http.Url

interface SubsonicApi {

    @GET
    suspend fun ping(@Url url: String): SubsonicEnvelope<PingBody>

    @GET
    suspend fun getArtists(@Url url: String): SubsonicEnvelope<ArtistsBody>

    @GET
    suspend fun getArtistsPage(
        @Url url: String,
        @Query("size") size: Int = 500,
        @Query("offset") offset: Int = 0,
    ): SubsonicEnvelope<ArtistsBody>

    @GET
    suspend fun getArtist(
        @Url url: String,
        @Query("id") id: String,
    ): SubsonicEnvelope<ArtistBody>

    @GET
    suspend fun getArtistAlbumsPage(
        @Url url: String,
        @Query("id") id: String,
        @Query("size") size: Int = 500,
        @Query("offset") offset: Int = 0,
    ): SubsonicEnvelope<ArtistBody>

    @GET
    suspend fun getArtistInfo(
        @Url url: String,
        @Query("id") id: String,
    ): SubsonicEnvelope<ArtistInfoBody>

    @GET
    suspend fun getAlbum(
        @Url url: String,
        @Query("id") id: String,
    ): SubsonicEnvelope<AlbumBody>

    @GET
    suspend fun getAlbumList2(
        @Url url: String,
        @Query("type") type: String = "alphabeticalByName",
        @Query("size") size: Int = 500,
        @Query("offset") offset: Int = 0,
        @Query("musicFolderId") musicFolderId: String? = null,
    ): SubsonicEnvelope<AlbumListBody>

    @GET
    suspend fun search3(
        @Url url: String,
        @Query("query") query: String,
        @Query("songCount") songCount: Int = 100,
        @Query("albumCount") albumCount: Int = 50,
        @Query("artistCount") artistCount: Int = 50,
        /** OpenSubsonic extension; servers that ignore it repeat page 0. */
        @Query("songOffset") songOffset: Int = 0,
    ): SubsonicEnvelope<SearchBody>

    @GET
    suspend fun getPlaylists(@Url url: String): SubsonicEnvelope<PlaylistsBody>

    @GET
    suspend fun getPlaylist(
        @Url url: String,
        @Query("id") id: String,
    ): SubsonicEnvelope<PlaylistBody>

    @GET
    suspend fun createPlaylist(
        @Url url: String,
        @Query("name") name: String,
        @Query("playlistId") playlistId: String? = null,
        @Query("songId") songIds: List<String> = emptyList(),
    ): SubsonicEnvelope<CreatePlaylistBody>

    @GET
    suspend fun updatePlaylist(
        @Url url: String,
        @Query("playlistId") playlistId: String,
        @Query("name") name: String? = null,
        @Query("songId") songIds: List<String> = emptyList(),
        @Query("songIndexToRemove") removeIndices: List<Int> = emptyList(),
    ): SubsonicEnvelope<BasicBody>

    @GET
    suspend fun deletePlaylist(
        @Url url: String,
        @Query("id") id: String,
    ): SubsonicEnvelope<BasicBody>

    @GET
    suspend fun getScanStatus(@Url url: String): SubsonicEnvelope<ScanStatusBody>

    @GET
    suspend fun getMusicFolders(@Url url: String): SubsonicEnvelope<MusicFoldersBody>

    @GET
    suspend fun scrobble(
        @Url url: String,
        @Query("id") id: String,
        @Query("submission") submission: Boolean = true,
    ): SubsonicEnvelope<BasicBody>

    /** Rating 0 clears the user's rating on the server. */
    @GET
    suspend fun setRating(
        @Url url: String,
        @Query("id") id: String,
        @Query("rating") rating: Int,
    ): SubsonicEnvelope<BasicBody>

    @Streaming
    @GET
    suspend fun stream(
        @Url url: String,
        @QueryMap params: Map<String, String> = emptyMap(),
    ): ResponseBody

    @Streaming
    @GET
    suspend fun coverArt(
        @Url url: String,
        @QueryMap params: Map<String, String> = emptyMap(),
    ): ResponseBody
}
