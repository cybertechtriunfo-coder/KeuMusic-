package moe.rukamori.archivetune.audiodsp

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import java.util.IdentityHashMap

class DualForwardingPlayer(
    private val playerA: Player,
) : ForwardingPlayer(playerA) {
    var activePlayer: Player = playerA
        private set

    /** Optional source-aware navigation hooks used while a dedicated video player is attached. */
    var onNextMediaItemRequested: (() -> Boolean)? = null
    var onPreviousMediaItemRequested: (() -> Boolean)? = null
    var canHandleNextMediaItem: (() -> Boolean)? = null
    var canHandlePreviousMediaItem: (() -> Boolean)? = null

    override fun seekToNextMediaItem() {
        if (canHandleNextMediaItem?.invoke() == true && onNextMediaItemRequested?.invoke() == true) return
        super.seekToNextMediaItem()
    }

    override fun seekToPreviousMediaItem() {
        if (canHandlePreviousMediaItem?.invoke() == true && onPreviousMediaItemRequested?.invoke() == true) return
        super.seekToPreviousMediaItem()
    }

    override fun seekToNext() {
        if (canHandleNextMediaItem?.invoke() == true && onNextMediaItemRequested?.invoke() == true) return
        super.seekToNext()
    }

    override fun seekToPrevious() {
        if (canHandlePreviousMediaItem?.invoke() == true && onPreviousMediaItemRequested?.invoke() == true) return
        super.seekToPrevious()
    }

    override fun hasNextMediaItem(): Boolean =
        canHandleNextMediaItem?.invoke() == true || super.hasNextMediaItem()

    override fun hasPreviousMediaItem(): Boolean =
        canHandlePreviousMediaItem?.invoke() == true || super.hasPreviousMediaItem()

    override fun isCommandAvailable(command: Int): Boolean =
        when (command) {
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ->
                canHandleNextMediaItem?.invoke() == true || super.isCommandAvailable(command)
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                canHandlePreviousMediaItem?.invoke() == true || super.isCommandAvailable(command)
            else -> super.isCommandAvailable(command)
        }

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands().buildUpon()
        if (canHandleNextMediaItem?.invoke() == true) {
            commands.add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        }
        if (canHandlePreviousMediaItem?.invoke() == true) {
            commands.add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        }
        return commands.build()
    }

    fun attachPlayer(newPlayer: Player) {
        if (activePlayer === newPlayer) return
        val previous = activePlayer
        setWrappedPlayer(newPlayer)
        activePlayer = newPlayer
        migrateListeners(from = previous, to = newPlayer)
    }

    private fun setWrappedPlayer(newPlayer: Player) {
        playerField.set(this, newPlayer)
    }

    @Suppress("UNCHECKED_CAST")
    private fun migrateListeners(from: Player, to: Player) {
        val map =
            runCatching {
                listenersField.get(this) as? IdentityHashMap<Player.Listener, Player.Listener>
            }.getOrNull() ?: return

        val timeline = to.currentTimeline
        val mediaItem = to.currentMediaItem
        val playbackState = to.playbackState
        val playWhenReady = to.playWhenReady
        val isPlaying = to.isPlaying

        synchronized(map) {
            for (forwardingListener in map.values) {
                runCatching { from.removeListener(forwardingListener) }
                runCatching { to.addListener(forwardingListener) }
                runCatching {
                    forwardingListener.onTimelineChanged(timeline, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)
                    if (mediaItem != null) {
                        forwardingListener.onMediaItemTransition(mediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
                    }
                    forwardingListener.onPlaybackParametersChanged(to.playbackParameters)
                    forwardingListener.onPlaybackStateChanged(playbackState)
                    forwardingListener.onPlayWhenReadyChanged(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                    forwardingListener.onIsPlayingChanged(isPlaying)
                    forwardingListener.onAvailableCommandsChanged(availableCommands)
                }
            }
        }
    }

    companion object {
        private val playerField =
            ForwardingPlayer::class.java.getDeclaredField("player").apply {
                isAccessible = true
            }

        private val listenersField =
            ForwardingPlayer::class.java.getDeclaredField("listeners").apply {
                isAccessible = true
            }
    }
}

enum class PlayerRole {
    MASTER,
    STANDBY,
}

data class DualPlayerRoleHolder(
    var playerA: PlayerRole = PlayerRole.MASTER,
    var playerB: PlayerRole = PlayerRole.STANDBY,
) {
    fun swap() {
        val temp = playerA
        playerA = playerB
        playerB = temp
    }

    fun reset() {
        playerA = PlayerRole.MASTER
        playerB = PlayerRole.STANDBY
    }
}

fun shouldUseLegacyPath(durationMs: Long): Boolean = durationMs <= 0L
