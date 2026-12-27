package com.jaygindin.graincraft.app.sync.drive

import com.jaygindin.graincraft.app.platform.DesktopExternalBrowser
import com.jaygindin.graincraft.app.sync.RemoteFiles
import com.jaygindin.graincraft.app.sync.RemoteFilesContract
import com.jaygindin.graincraft.app.sync.auth.AccessTokens
import com.jaygindin.graincraft.app.sync.auth.FakeTokenStore
import com.jaygindin.graincraft.app.sync.auth.GoogleAuth
import com.jaygindin.graincraft.app.sync.auth.OAuthClient
import com.jaygindin.graincraft.app.sync.auth.RefreshedTokens
import com.jaygindin.graincraft.app.sync.auth.Secret
import com.jaygindin.graincraft.app.sync.auth.SignInResult
import com.jaygindin.graincraft.app.sync.auth.desktopHttpClient
import com.jaygindin.graincraft.app.sync.auth.desktopSignIn
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.readText
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.AfterClass
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass

private const val CLIENT = "GRAINCRAFT_TEST_GOOGLE_CLIENT"
private const val TEST_FOLDER = "GrainCraft Studio test"

/**
 * The same rules against Google itself. It runs only when [CLIENT] names the JSON file of an OAuth
 * client from Google Cloud Console, and someone has to approve the sign-in in their browser. It
 * works in folders of its own, puts them in Drive's trash at the end and keeps no sign-in.
 */
class RealDriveContractTest : RemoteFilesContract(::newFolder) {
  companion object {
    private val http by lazy { desktopHttpClient() }
    private var signedIn: AccessTokens? = null

    private fun newFolder(): () -> RemoteFiles {
      val folder = "$TEST_FOLDER ${UUID.randomUUID()}"
      val tokens = checkNotNull(signedIn)
      return { GoogleDriveFiles(http, tokens, System::currentTimeMillis, folder) }
    }

    @BeforeClass
    @JvmStatic
    fun signIn() {
      val file = System.getenv(CLIENT)
      assumeTrue("$CLIENT is not set", !file.isNullOrEmpty())
      val json = Json.parseToJsonElement(Path.of(file).readText()).jsonObject
      val values = checkNotNull(json["installed"]).jsonObject
      fun value(name: String) = Secret(values.getValue(name).jsonPrimitive.content)
      val client = OAuthClient(value("client_id"), value("client_secret"))
      val auth = GoogleAuth(http, client, System::currentTimeMillis)
      val result = runBlocking { desktopSignIn(auth, DesktopExternalBrowser()).signIn() }
      check(result is SignInResult.SignedIn) { "Not signed in: ${result::class.simpleName}" }
      // Without the tokens that came along, so that renewing them is tried too.
      val store = FakeTokenStore().apply { saved[result.account] = checkNotNull(result.refresh) }
      signedIn = RefreshedTokens(auth, store, result.account, System::currentTimeMillis)
    }

    @AfterClass
    @JvmStatic
    fun removeFolders() {
      val api = DriveApi(http, signedIn ?: return)
      val trash = buildJsonObject { put("trashed", true) }
      runBlocking {
        api
          .list("trashed = false and mimeType = '$FOLDER_TYPE'")
          .filter { it.name.startsWith("$TEST_FOLDER ") }
          .forEach { api.update(it.id, trash) }
      }
    }
  }
}
