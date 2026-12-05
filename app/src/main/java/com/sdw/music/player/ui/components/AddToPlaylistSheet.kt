package com.sdw.music.player.ui.components

import androidx.compose.foundation.background
import com.sdw.music.player.ui.components.SDWDivider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sdw.music.player.ui.theme.SDWShapes
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import androidx.compose.foundation.Image
import com.sdw.music.player.ui.components.DefaultCoverImage
import com.sdw.music.player.ui.components.glassSurface
import com.sdw.music.player.R
import com.sdw.music.player.Song
import com.sdw.music.player.core.library.PlaylistManager
import com.sdw.music.player.core.library.Playlist
import com.sdw.music.player.core.audio.metadata.SongSpecReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 长按歌曲 -> 添加到歌单 的统一底部弹窗。
 * 顶部显示歌曲信息；支持"新建歌单"（输入名字）与选择现有歌单。
 * 已在歌单中的歌曲显示 ✓ 标记，再次点击不重复添加。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    song: Song,
    onDismiss: () -> Unit,
    // 【Lyrico 联动】长按歌曲弹出的菜单里，提供「用 Lyrico 编辑」入口（为 null 时不显示）
    onEditWithLyrico: ((Song) -> Unit)? = null,
    // [2026-10-25] 用户要求：长按菜单增加「删除」。仅歌曲列表长按传入，批量场景不传（不显示）
    onDelete: (() -> Unit)? = null,
    songs: List<Song>? = null,
    title: String? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    // 歌单列表 —— 用 mutableStateList 包一层，创建后立即刷新
    val playlists = remember { mutableStateListOf<Playlist>().apply { addAll(PlaylistManager.getPlaylists()) } }
    val existingIds = remember(song.id, playlists) {
        playlists.filter { song.id in it.songIds }.map { it.id }.toSet()
    }

    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf<String?>(null) }

    // 【歌曲信息】视图切换 + 懒加载音频规格（IO 线程读文件头，避免阻塞主线程）
    var showInfo by remember { mutableStateOf(false) }
    var spec by remember { mutableStateOf<SongSpecReader.Spec?>(null) }
    LaunchedEffect(song.id, showInfo) {
        if (showInfo) {
            spec = withContext(Dispatchers.IO) { SongSpecReader.specFor(song) }
        }
    }
    val fileSizeText = remember(song.id, showInfo) {
        if (!showInfo) "" else {
            val p = song.filePath.ifBlank { song.path }
            try {
                val bytes = when {
                    p.startsWith("content://") -> 0L // content URI 无直接文件大小，跳过
                    p.startsWith("file://") -> File(android.net.Uri.parse(p).path ?: "").length()
                    else -> File(p).length()
                }
                if (bytes > 0L) {
                    when {
                        bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
                        bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
                        else -> "%.0f KB".format(bytes / 1024.0)
                    }
                } else ""
            } catch (_: Throwable) { "" }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onBackground,
        scrimColor = Color.Black.copy(alpha = 0.5f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        // [V8.117] 去掉顶部拖拽小短条；下滑关闭不受影响。
        dragHandle = null
    ) {
        // [V8.117] 独立 Dialog 窗口需自行隐藏状态栏。
        SheetImmersiveStatusBar()
        // 【V9.25】长按菜单弹出时把背后的主界面虚化成毛玻璃（API31+ 窗口级真实模糊）。
        SheetBackgroundBlur(radiusDp = 24f)
        if (showInfo) {
            SongInfoView(
                song = song,
                spec = spec,
                fileSizeText = fileSizeText,
                onBack = { showInfo = false }
            )
        } else {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            // ── 歌曲信息 ──
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(SDWShapes.Thumb),
                    contentAlignment = Alignment.Center
                ) {
                    DefaultCoverImage(song.title, song.artist, Modifier.fillMaxSize(), SDWShapes.Thumb)
                    val painter = rememberAsyncImagePainter(
                        model = remember(song.albumArtUri) {
                            ImageRequest.Builder(context)
                                .data(song.albumArtUri)
                                .size(88, 88)
                                .allowHardware(false)
                                .crossfade(false)
                                .build()
                        },
                        contentScale = ContentScale.Crop
                    )
                    Image(painter = painter, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val batch = songs
                    if (batch == null) {
                        Text(song.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist.ifBlank { stringResource(R.string.unknown_artist) }, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        Text(
                            "${batch.size} songs", style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(title ?: song.title, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            SDWDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))

            // ── 歌曲信息入口 ──
            Row(
                modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row, fillBoost = 0f).clickable { showInfo = true }.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Info, stringResource(R.string.action_song_info), tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.action_song_info), color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodyLarge)
            }

            // ── 用 Lyrico 编辑（仅在提供回调时长按菜单显示）──
            onEditWithLyrico?.let { edit ->
                Row(
                    modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row, fillBoost = 0f).clickable {
                        edit(song); onDismiss()
                    }.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Edit, stringResource(R.string.action_edit_with_lyrico), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.action_edit_with_lyrico), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
                }
                SDWDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            }

            // ── 删除歌曲（仅单曲长按菜单显示；点后由调用方弹确认框）──
            onDelete?.let { del ->
                Row(
                    modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row, fillBoost = 0f).clickable {
                        del(); onDismiss()
                    }.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Delete, stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                }
                SDWDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            }

            SDWDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))

            // ── 新建歌单入口 ──
            Row(
                modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row, fillBoost = 0f).clickable { showCreate = true }.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, stringResource(R.string.action_add), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.playlist_create_new), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
            }

            // ── 现有歌单列表 ──
            if (playlists.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.playlist_no_playlists), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Text(
                    stringResource(R.string.playlist_add_to),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    val batch = songs
                    items(playlists, key = { it.id }) { pl ->
                        val contains = if (batch == null) song.id in pl.songIds else batch.all { it.id in pl.songIds }
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .glassSurface(shape = SDWShapes.Row, fillBoost = 0f)
                                .clickable(enabled = !contains) {
                                    if (batch == null) {
                                        if (PlaylistManager.addSongToPlaylist(pl.id, song.id)) {
                                            playlists[playlists.indexOfFirst { it.id == pl.id }] =
                                                playlists.first { it.id == pl.id }.copy(songIds = playlists.first { it.id == pl.id }.songIds + song.id)
                                            toast = context.getString(R.string.playlist_added_to, pl.name)
                                        } else {
                                            toast = context.getString(R.string.playlist_already_in, pl.name)
                                        }
                                    } else {
                                        val added = PlaylistManager.addSongsToPlaylist(pl.id, batch.map { it.id })
                                        if (added > 0) {
                                            playlists[playlists.indexOfFirst { it.id == pl.id }] =
                                                playlists.first { it.id == pl.id }.copy(songIds = (playlists.first { it.id == pl.id }.songIds + batch.map { it.id }.filter { id -> id !in playlists.first { it.id == pl.id }.songIds }))
                                            toast = context.getString(R.string.playlist_added_to, pl.name)
                                        } else {
                                            toast = context.getString(R.string.playlist_already_in, pl.name)
                                        }
                                    }
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.QueueMusic, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(pl.name, color = if (contains) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onBackground,
                                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (contains) {
                                Icon(Icons.Default.Check, stringResource(R.string.playlist_in_playlist), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            } else {
                                Text("${pl.songIds.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }

            // ── 提示 ──
            toast?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
        }
        }
    }

    // ── 新建歌单对话框 ──
    if (showCreate) {
        // [P2 · M3 Expressive] 全站弹窗统一到 SDWAlertDialog（玻璃容器 + Panel 圆角）
        SDWAlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(stringResource(R.string.playlist_create_new), color = MaterialTheme.colorScheme.onBackground) },
            text = {
                // [P2] 描边式 → 容器式（半透明玻璃），与主界面搜索框统一
                TextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text(stringResource(R.string.playlist_name_hint), color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    shape = SDWShapes.Media
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val pl = PlaylistManager.createPlaylist(newName.trim())
                        val batch = songs
                        if (batch == null) {
                            PlaylistManager.addSongToPlaylist(pl.id, song.id)
                        } else {
                            PlaylistManager.addSongsToPlaylist(pl.id, batch.map { it.id })
                        }
                        playlists.add(0, pl)
                        newName = ""
                        showCreate = false
                        toast = context.getString(R.string.playlist_added_to, pl.name)
                    }
                ) {
                    Text(stringResource(R.string.action_create), color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

/**
 * 歌曲详情视图 —— 从长按菜单「歌曲信息」进入。
 * 展示：歌名/歌手/专辑/时长 + 音频规格(格式/位深/采样率/码率) + BPM/调性/流派 + 文件大小/路径。
 * 音频规格由 [SongSpecReader] 懒读取（调用方已在 IO 线程取好传入）。
 */
@Composable
private fun SongInfoView(
    song: Song,
    spec: SongSpecReader.Spec?,
    fileSizeText: String,
    onBack: () -> Unit
) {
    // 预先在 composable 作用域取好所有字符串（buildList lambda 非 composable，不能直接调 stringResource）
    val unknown = stringResource(R.string.song_info_unknown)
    val lTitle = stringResource(R.string.song_info_title)
    val lArtist = stringResource(R.string.song_info_artist)
    val lAlbum = stringResource(R.string.song_info_album)
    val lDuration = stringResource(R.string.song_info_duration)
    val lFormat = stringResource(R.string.song_info_format)
    val lBitDepth = stringResource(R.string.song_info_bitdepth)
    val lSampleRate = stringResource(R.string.song_info_samplerate)
    val lBitrate = stringResource(R.string.song_info_bitrate)
    val lBpm = stringResource(R.string.song_info_bpm)
    val lKey = stringResource(R.string.song_info_key)
    val lGenre = stringResource(R.string.song_info_genre)
    val lSize = stringResource(R.string.song_info_size)
    val lPath = stringResource(R.string.song_info_path)
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        // 顶部标题栏（返回 + 标题）
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, stringResource(R.string.action_cancel), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.song_info_title), style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f).padding(start = 4.dp))
        }

        Spacer(Modifier.height(4.dp))

        // 信息行
        val dur = formatDuration(song.duration)
        val p = song.filePath.ifBlank { song.path }
        val rows = buildList {
            add(lTitle to song.title.ifBlank { unknown })
            add(lArtist to song.artist.ifBlank { unknown })
            add(lAlbum to song.album.ifBlank { unknown })
            if (dur.isNotBlank()) add(lDuration to dur)
            spec?.let { s ->
                add(lFormat to s.format)
                if (s.bitDepth > 0) add(lBitDepth to "${s.bitDepth} bit")
                if (s.sampleRate > 0) add(lSampleRate to "${s.sampleRate / 1000.0} kHz")
                if (s.bitrate > 0) add(lBitrate to "${s.bitrate} kbps")
            }
            if (song.bpm > 0) add(lBpm to "${song.bpm}")
            if (song.key.isNotBlank()) add(lKey to song.key)
            if (song.genre.isNotBlank()) add(lGenre to song.genre)
            if (fileSizeText.isNotBlank()) add(lSize to fileSizeText)
            if (p.isNotBlank()) add(lPath to p)
        }

        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(rows) { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(label, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(88.dp))
                    Text(value, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                }
                SDWDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            }
        }
    }
}
