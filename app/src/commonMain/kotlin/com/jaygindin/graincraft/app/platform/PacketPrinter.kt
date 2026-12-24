package com.jaygindin.graincraft.app.platform

/** What came of handing pages to the system's print screen. */
sealed interface PrintResult {
  /** The print screen has closed. The system does not say whether the user printed or cancelled. */
  data object Closed : PrintResult

  data class Failed(val reason: String) : PrintResult
}

/** Opens the system's print screen, which also saves PDFs. */
interface PacketPrinter {
  /** Prints [html] as a job called [jobName], and returns when the print screen closes. */
  suspend fun print(jobName: String, html: String): PrintResult
}
