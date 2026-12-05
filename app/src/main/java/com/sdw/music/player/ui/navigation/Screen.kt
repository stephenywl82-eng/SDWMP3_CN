package com.sdw.music.player.ui.navigation

import android.net.Uri
import com.sdw.music.player.core.library.FolderPathRegistry

sealed class Screen(val route: String) {
    data object SongList : Screen("songList")
    data object Player : Screen("player")
    data object LyricFullscreen : Screen("lyricFullscreen")
    data object Settings : Screen("settings")
    data object FolderList : Screen("folderList")
    data object FolderDetail : Screen("folderDetail/{token}") {
        fun createRoute(path: String) = "folderDetail/${FolderPathRegistry.put(path)}"
    }
    data object PlaylistList : Screen("playlistList")
    data object PlaylistDetail : Screen("playlistDetail/{playlistId}") {
        fun createRoute(playlistId: Long) = "playlistDetail/$playlistId"
    }
    data object Equalizer : Screen("equalizer")
    data object Mseb : Screen("mseb")
    data object ParametricEq : Screen("peq")
    data object LyricSearch : Screen("lyricSearch/{songId}/{songTitle}/{songArtist}") {
        fun createRoute(songId: Long, title: String, artist: String) =
            "lyricSearch/$songId/$title/$artist"
    }
    data object AlbumList : Screen("albumList")
    data object CoverFlow : Screen("coverFlow")
    data object AlbumSong : Screen("albumSong/{albumName}") {
        fun createRoute(albumName: String) = "albumSong/${Uri.encode(albumName)}"
    }
    data object ArtistList : Screen("artistList")
    data object ArtistSong : Screen("artistSong/{artistName}") {
        fun createRoute(artistName: String) = "artistSong/${Uri.encode(artistName)}"
    }
    data object AudioDiagnostic : Screen("audioDiagnostic")
    data object AudioQuality : Screen("audioQuality")
    data object CoverEmbed : Screen("coverEmbed")
    data object TapeDeck : Screen("tapeDeck")   // [V9.61] 磁带滤镜独立页面
    data object SongPicker : Screen("songPicker/{playlistId}") {
        fun createRoute(playlistId: Long) = "songPicker/$playlistId"
    }
}
