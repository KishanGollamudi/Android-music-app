package com.example.player

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

interface YouTubeEngineListener {
    fun onYouTubeReady()
    fun onYouTubeStateChanged(isPlaying: Boolean, isBuffering: Boolean, ended: Boolean)
    fun onYouTubeProgress(positionMs: Long, durationMs: Long)
    fun onYouTubeEmbedBlocked(videoId: String, errorCode: Int)
    fun onYouTubeError(videoId: String, errorCode: Int)
}

/**
 * Hidden/off-screen audio-only YouTube IFrame API engine.
 * - Mounted on a persistent 1.dp / alpha(0.01f) WebView (never View.GONE).
 * - Loaded via loadDataWithBaseURL("https://www.youtube.com", ...) with matching origin & referrer.
 * - Mounts onto a <div> so reloading/reusing never locks the engine permanently.
 */
class YouTubeAudioEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var listener: YouTubeEngineListener? = null
    private var htmlBootstrapped = false
    private var pendingVideoId: String? = null
    private var currentVideoId: String = ""
    private var desiredVolumePercent: Int = 100

    @Volatile
    var isReady: Boolean = false
        private set

    fun setListener(listener: YouTubeEngineListener?) {
        this.listener = listener
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun attachWebView(view: WebView) {
        if (webView === view && htmlBootstrapped) return
        webView = view
        isReady = false
        htmlBootstrapped = false

        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = false
        }
        view.webChromeClient = WebChromeClient()
        view.webViewClient = WebViewClient()
        view.removeJavascriptInterface("NaadaYouTubeBridge")
        view.addJavascriptInterface(JsBridge(), "NaadaYouTubeBridge")
        bootstrapIframeHtml(view)
    }

    fun detachWebView(view: WebView) {
        if (webView === view) {
            runJs("try { if (player && player.stopVideo) player.stopVideo(); } catch(e) {}")
            webView = null
            isReady = false
            htmlBootstrapped = false
        }
    }

    private fun bootstrapIframeHtml(view: WebView) {
        htmlBootstrapped = true
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="referrer" content="origin" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <style>
                html, body { margin: 0; padding: 0; background: #12131A; overflow: hidden; }
                #player { width: 100vw; height: 100vh; }
              </style>
            </head>
            <body>
              <div id="player"></div>
              <script src="https://www.youtube.com/iframe_api" referrerpolicy="origin"></script>
              <script>
                var player = null;
                var currentVideoId = "";
                var pendingLoadId = "";
                var targetVolume = 100;

                function ensurePlayerReady() {
                  if (player || !window.YT || !YT.Player) return;
                  var hostDiv = document.getElementById('player');
                  if (!hostDiv) {
                    hostDiv = document.createElement('div');
                    hostDiv.id = 'player';
                    document.body.appendChild(hostDiv);
                  }
                  player = new YT.Player('player', {
                    width: '200',
                    height: '200',
                    playerVars: {
                      autoplay: 1,
                      controls: 0,
                      disablekb: 1,
                      fs: 0,
                      iv_load_policy: 3,
                      modestbranding: 1,
                      playsinline: 1,
                      rel: 0,
                      enablejsapi: 1,
                      origin: 'https://www.youtube.com',
                      widget_referrer: 'https://www.youtube.com'
                    },
                    events: {
                      onReady: function() {
                        try {
                          player.setVolume(targetVolume);
                          var iframe = player.getIframe && player.getIframe();
                          if (iframe) iframe.setAttribute('referrerpolicy', 'origin');
                        } catch (e) {}
                        NaadaYouTubeBridge.onReady();
                        if (pendingLoadId) {
                          var vid = pendingLoadId;
                          pendingLoadId = "";
                          loadAndPlayVideo(vid);
                        }
                      },
                      onStateChange: function(event) {
                        NaadaYouTubeBridge.onStateChange(event.data);
                      },
                      onError: function(event) {
                        NaadaYouTubeBridge.onError(event.data, currentVideoId);
                      }
                    }
                  });
                }

                function onYouTubeIframeAPIReady() {
                  ensurePlayerReady();
                }

                function loadAndPlayVideo(videoId) {
                  currentVideoId = videoId || "";
                  if (!player || typeof player.loadVideoById !== 'function') {
                    pendingLoadId = currentVideoId;
                    ensurePlayerReady();
                    return;
                  }
                  try {
                    player.setVolume(targetVolume);
                    player.loadVideoById({ videoId: currentVideoId, startSeconds: 0 });
                    player.playVideo();
                  } catch (e) {}
                }

                function playCurrent() {
                  try { if (player && player.playVideo) player.playVideo(); } catch (e) {}
                }

                function pauseCurrent() {
                  try { if (player && player.pauseVideo) player.pauseVideo(); } catch (e) {}
                }

                function stopCurrent() {
                  pendingLoadId = "";
                  try { if (player && player.stopVideo) player.stopVideo(); } catch (e) {}
                }

                function seekToSeconds(sec) {
                  try { if (player && player.seekTo) player.seekTo(sec, true); } catch (e) {}
                }

                function setVol(vol) {
                  targetVolume = Math.max(0, Math.min(100, vol));
                  try { if (player && player.setVolume) player.setVolume(targetVolume); } catch (e) {}
                }

                function pollState() {
                  try {
                    if (player && typeof player.getCurrentTime === 'function') {
                      var cur = Math.floor((player.getCurrentTime() || 0) * 1000);
                      var dur = Math.floor((player.getDuration() || 0) * 1000);
                      NaadaYouTubeBridge.onProgress(cur, dur);
                    }
                  } catch (e) {}
                }
              </script>
            </body>
            </html>
        """.trimIndent()

        view.loadDataWithBaseURL(
            "https://www.youtube.com",
            html,
            "text/html",
            "UTF-8",
            "https://www.youtube.com"
        )
    }

    fun loadAndPlay(videoId: String) {
        currentVideoId = videoId
        pendingVideoId = videoId
        val safeId = JSONObject.quote(videoId)
        mainHandler.post {
            val view = webView
            if (view != null && !htmlBootstrapped) {
                bootstrapIframeHtml(view)
            }
            runJs("setVol($desiredVolumePercent); loadAndPlayVideo($safeId);")
        }
    }

    fun play() {
        runJs("playCurrent();")
    }

    fun pause() {
        runJs("pauseCurrent();")
    }

    fun stop() {
        pendingVideoId = null
        currentVideoId = ""
        runJs("stopCurrent();")
    }

    fun seekTo(positionMs: Long) {
        val sec = (positionMs.coerceAtLeast(0L) / 1000.0)
        runJs("seekToSeconds($sec);")
    }

    fun setVolume(volume: Float) {
        desiredVolumePercent = (volume.coerceIn(0f, 1f) * 100f).toInt()
        runJs("setVol($desiredVolumePercent);")
    }

    fun pollProgress() {
        if (!isReady) return
        runJs("pollState();")
    }

    private fun runJs(script: String) {
        mainHandler.post {
            webView?.evaluateJavascript(script, null)
        }
    }

    private inner class JsBridge {
        @JavascriptInterface
        fun onReady() {
            isReady = true
            mainHandler.post {
                listener?.onYouTubeReady()
                val vid = pendingVideoId
                if (!vid.isNullOrBlank()) {
                    pendingVideoId = null
                    val safeId = JSONObject.quote(vid)
                    runJs("setVol($desiredVolumePercent); loadAndPlayVideo($safeId);")
                }
            }
        }

        @JavascriptInterface
        fun onStateChange(state: Int) {
            // YT.PlayerState: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued
            val isPlaying = state == 1
            val isBuffering = state == 3
            val ended = state == 0
            mainHandler.post {
                listener?.onYouTubeStateChanged(isPlaying, isBuffering, ended)
            }
        }

        @JavascriptInterface
        fun onProgress(posMs: Long, durMs: Long) {
            mainHandler.post {
                listener?.onYouTubeProgress(posMs.coerceAtLeast(0L), durMs.coerceAtLeast(0L))
            }
        }

        @JavascriptInterface
        fun onError(code: Int, videoId: String?) {
            val resolvedId = videoId?.takeIf { it.isNotBlank() } ?: currentVideoId
            mainHandler.post {
                // Treat 101/150/152/153 as embed-blocked so the controller silently falls back
                // to a playable native ExoPlayer match or skips without ever launching YouTube.
                if (code == 101 || code == 150 || code == 152 || code == 153) {
                    listener?.onYouTubeEmbedBlocked(resolvedId, code)
                } else {
                    listener?.onYouTubeError(resolvedId, code)
                }
            }
        }
    }
}
