package com.example.data.remote

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface MehfilApiService {

    @POST("api/auth/login")
    suspend fun login(@Body body: RequestBody): Response<ResponseBody>

    @POST("api/login")
    suspend fun loginLegacy(@Body body: RequestBody): Response<ResponseBody>

    @POST("api/auth/register")
    suspend fun register(@Body body: RequestBody): Response<ResponseBody>

    @GET("api/auth/me")
    suspend fun getSessionMe(): Response<ResponseBody>

    @GET("api/me")
    suspend fun getMeLegacy(): Response<ResponseBody>

    @POST("api/auth/logout")
    suspend fun logout(): Response<ResponseBody>

    @GET("rest/ping.view")
    suspend fun subsonicPing(
        @Query("u") username: String,
        @Query("p") password: String,
        @Query("v") version: String = "1.16.1",
        @Query("c") client: String = "mehfil-android",
        @Query("f") format: String = "json"
    ): Response<ResponseBody>

    @GET("api/home")
    suspend fun getHome(): Response<ResponseBody>

    @GET("api/search")
    suspend fun search(
        @Query("q") q: String,
        @Query("query") query: String = q
    ): Response<ResponseBody>

    @GET("api/live-radio")
    suspend fun getLiveRadio(
        @Query("tag") tag: String? = null
    ): Response<ResponseBody>

    @GET("api/radio/{songId}")
    suspend fun getRadioForSong(
        @Path("songId") songId: String
    ): Response<ResponseBody>

    @GET("api/radio")
    suspend fun getMoodRadio(
        @Query("mood") mood: String,
        @Query("tag") tag: String = mood
    ): Response<ResponseBody>

    @GET("api/album/{id}")
    suspend fun getAlbumDetail(@Path("id") id: String): Response<ResponseBody>

    @GET("api/artist/{id}")
    suspend fun getArtistDetail(@Path("id") id: String): Response<ResponseBody>

    @GET("api/playlist/{id}")
    suspend fun getPlaylistDetail(@Path("id") id: String): Response<ResponseBody>

    @GET("api/songs/{id}")
    suspend fun getSongById(@Path("id") id: String): Response<ResponseBody>

    @GET("api/song/{id}")
    suspend fun getSingleSong(@Path("id") id: String): Response<ResponseBody>

    @GET("api/songs")
    suspend fun getSongsByQueryId(
        @Query("id") id: String,
        @Query("ids") ids: String = id
    ): Response<ResponseBody>

    @GET("api/stream")
    suspend fun getStreamInfo(@Query("id") id: String): Response<ResponseBody>

    @GET("api/lyrics")
    suspend fun getLyrics(
        @Query("track") track: String,
        @Query("artist") artist: String,
        @Query("album") album: String = "",
        @Query("duration") duration: Int = 0
    ): Response<ResponseBody>

    @GET("api/favorites")
    suspend fun getFavorites(): Response<ResponseBody>

    @POST("api/favorites/{songId}")
    suspend fun addFavorite(
        @Path("songId") songId: String,
        @Body body: RequestBody
    ): Response<ResponseBody>

    @DELETE("api/favorites/{songId}")
    suspend fun removeFavorite(@Path("songId") songId: String): Response<ResponseBody>

    @GET("api/playlists")
    suspend fun getPlaylists(): Response<ResponseBody>

    @POST("api/playlists")
    suspend fun createPlaylist(@Body body: RequestBody): Response<ResponseBody>

    @POST("api/playlists/{id}/songs")
    suspend fun addSongToPlaylist(
        @Path("id") playlistId: String,
        @Body body: RequestBody
    ): Response<ResponseBody>

    @DELETE("api/playlists/{id}/songs/{songId}")
    suspend fun removeSongFromPlaylist(
        @Path("id") playlistId: String,
        @Path("songId") songId: String
    ): Response<ResponseBody>

    @DELETE("api/playlists/{id}")
    suspend fun deletePlaylist(@Path("id") playlistId: String): Response<ResponseBody>
}
