package app.lutusplay.data.simkl

import app.lutusplay.data.model.PlaybackTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Turns player events into Simkl scrobbles. Scrobbling must never break playback,
 * so every call runs on its own scope and swallows transport errors.
 */
class SimklTracker(
    private val client: SimklClient,
    private val session: SimklSession,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

    fun onPlay(target: PlaybackTarget) = send("start", target, progress = 0.0)
    fun onPause(target: PlaybackTarget, progress: Double) = send("pause", target, progress)
    fun onResume(target: PlaybackTarget, progress: Double) = send("start", target, progress)

    fun onStop(target: PlaybackTarget, progress: Double) = send("stop", target, progress)

    /** Marks the title watched regardless of how much was played. */
    fun markWatched(target: PlaybackTarget) = scope.launch {
        if (!client.isConfigured) return@launch
        val token = session.currentToken() ?: return@launch
        if (!session.isTrackingEnabled()) return@launch
        runCatching {
            val ids = SimklIds(imdb = target.imdbId())
            if (target.type == "movie") {
                client.addToHistory(
                    token,
                    SimklHistoryBody(movies = listOf(SimklHistoryMovie(ids, target.title, target.year))),
                )
            } else {
                client.addToHistory(
                    token,
                    SimklHistoryBody(
                        shows = listOf(
                            SimklHistoryShow(
                                ids = ids,
                                title = target.title,
                                year = target.year,
                                seasons = listOf(
                                    SimklHistorySeason(
                                        number = target.season ?: 1,
                                        episodes = listOf(SimklHistoryEpisode(target.episode ?: 1)),
                                    ),
                                ),
                            ),
                        ),
                    ),
                )
            }
        }
    }

    private fun send(action: String, target: PlaybackTarget, progress: Double) = scope.launch {
        if (!client.isConfigured) return@launch
        val token = session.currentToken() ?: return@launch
        if (!session.isTrackingEnabled()) return@launch
        val body = target.toScrobbleBody(progress)
        runCatching { client.scrobble(token, action, body) }
    }

    private fun PlaybackTarget.imdbId(): String? =
        id.takeIf { it.startsWith("tt") }?.substringBefore(':')

    private fun PlaybackTarget.toScrobbleBody(progress: Double): SimklScrobbleBody {
        val ids = SimklIds(imdb = imdbId())
        return if (type == "movie") {
            SimklScrobbleBody(
                movie = SimklMovie(title = title, year = year, ids = ids),
                progress = progress,
            )
        } else {
            SimklScrobbleBody(
                show = SimklShow(title = title, year = year, ids = ids),
                episode = SimklEpisode(
                    season = season ?: 1,
                    number = episode ?: 1,
                    title = episodeTitle,
                ),
                progress = progress,
            )
        }
    }
}
