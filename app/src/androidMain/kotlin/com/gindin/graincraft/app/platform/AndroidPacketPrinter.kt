package com.gindin.graincraft.app.platform

import android.app.Activity
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintManager
import android.util.AndroidRuntimeException
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Prints through a [WebView] that is never shown, which lays the packet's HTML out in pages. The
 * packet is a page of its own with nothing to fetch, so scripts and the network are off.
 *
 * @param activity the one on screen: Android opens its print screen only for an activity.
 * @param layoutLimit how long the pages may take before printing is given up. WebView says nothing
 *   when the process that lays them out dies while it starts.
 */
class AndroidPacketPrinter(
  private val activity: Activity,
  private val layoutLimit: Duration = 30.seconds,
) : PacketPrinter {
  override suspend fun print(jobName: String, html: String): PrintResult =
    withContext(Dispatchers.Main) {
      try {
        val result = CompletableDeferred<PrintResult>()
        val page = WebView(activity)
        page.settings.apply {
          javaScriptEnabled = false
          blockNetworkLoads = true
          allowFileAccess = false
          allowContentAccess = false
        }
        val client = PrintWhenLoaded(activity, jobName, result)
        page.webViewClient = client
        try {
          page.loadDataWithBaseURL(
            null,
            html.replace("</head>", "$PAGE_MARGINS</head>"),
            "text/html",
            "UTF-8",
            null,
          )
          withTimeoutOrNull(layoutLimit) { client.laidOut.await() }
          if (client.laidOut.isCompleted) result.await() else PrintResult.Failed(NOT_LAID_OUT)
        } finally {
          // Someone who leaves the board while its pages load gets no print screen later on.
          if (!client.opened) page.destroy()
        }
      } catch (e: AndroidRuntimeException) {
        // What WebView throws where the system has none, or is just updating it.
        PrintResult.Failed(e.message ?: "Android's web view is missing")
      }
    }
}

/** Opens the print screen once the page is laid out, and completes [result] when it closes. */
private class PrintWhenLoaded(
  private val activity: Activity,
  private val jobName: String,
  private val result: CompletableDeferred<PrintResult>,
) : WebViewClient() {
  /** Completes when the page is laid out, or is known never to be. */
  val laidOut = CompletableDeferred<Unit>()

  /** Whether the print screen was asked for, which then owns the view until it closes. */
  var opened = false
    private set

  override fun onPageFinished(view: WebView, url: String?) {
    laidOut.complete(Unit)
    // The board may have closed while the page loaded, and a page can report finishing twice.
    if (opened || activity.isFinishing || activity.isDestroyed) return
    val manager = activity.getSystemService(PrintManager::class.java)
    if (manager == null) {
      result.complete(PrintResult.Failed("this device can't print"))
      return
    }
    opened = true
    val pages = ClosingAdapter(view.createPrintDocumentAdapter(jobName), view, result)
    manager.print(jobName, pages, PrintAttributes.Builder().build())
  }

  override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
    result.complete(PrintResult.Failed(NOT_LAID_OUT))
    laidOut.complete(Unit)
    // Android would otherwise close the whole app.
    return true
  }
}

/**
 * Half an inch around every page. The packet leaves its margins to whatever prints it, as browsers
 * add their own, but Android adds none. It is set in the page's style and not in the print
 * attributes, whose margins WebView scales up several times over.
 */
private const val PAGE_MARGINS = "<style>@page { margin: 0.5in; }</style>"

private const val NOT_LAID_OUT = "the pages could not be laid out"

/** How long a closed print screen's view is kept, far longer than writing a packet takes. */
private const val LATE_ANSWER_MILLIS = 60_000L

/**
 * [pages], completing [result] when the print screen closes. It holds [view], which draws the pages
 * and has no other owner once the screen that asked for them is gone.
 */
private class ClosingAdapter(
  private val pages: PrintDocumentAdapter,
  private val view: WebView,
  private val result: CompletableDeferred<PrintResult>,
) : PrintDocumentAdapter() {
  override fun onStart() = pages.onStart()

  override fun onLayout(
    oldAttributes: PrintAttributes?,
    newAttributes: PrintAttributes,
    cancellationSignal: CancellationSignal?,
    callback: LayoutResultCallback,
    extras: Bundle?,
  ) =
    pages.onLayout(
      oldAttributes,
      newAttributes,
      cancellationSignal,
      callback,
      extras,
    )

  override fun onWrite(
    ranges: Array<out PageRange>,
    destination: ParcelFileDescriptor,
    cancellationSignal: CancellationSignal?,
    callback: WriteResultCallback,
  ) = pages.onWrite(ranges, destination, cancellationSignal, callback)

  override fun onFinish() {
    pages.onFinish()
    // The screen can close while WebView still writes the pages. Its answer then comes later, and
    // crashes the app if the view is gone, and Android has no public way to hear of it.
    Handler(Looper.getMainLooper()).postDelayed({ view.destroy() }, LATE_ANSWER_MILLIS)
    result.complete(PrintResult.Closed)
  }
}
