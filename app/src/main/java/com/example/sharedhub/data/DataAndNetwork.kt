package com.example.sharedhub.data

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton


@Serializable
data class SharedFile(
    val name: String,
    val size: Long,
    val isDirectory: Boolean,
    val mimeType: String? = null,
    val uriString: String? = null
)


@Singleton
class HostRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var server: NettyApplicationEngine? = null
    private var rootFolderUri: Uri? = null

    fun setRootFolder(uri: Uri) {
        rootFolderUri = uri
        // Persist permission
        context.contentResolver.takePersistableUriPermission(
            uri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
    }

    fun startServer(port: Int = 8080) {
        if (server != null) return

        server = embeddedServer(Netty, port) {
            install(io.ktor.server.plugins.contentnegotiation.ContentNegotiation) {
                json()
            }

            routing {

                get("/list") {
                    val files = getLocalFiles()
                    call.respond(files)
                }


                get("/download") {
                    val fileName = call.request.queryParameters["name"]
                    val file = findFile(fileName)
                    if (file != null) {
                        // FIX: Use 'this@HostRepository.context' to avoid conflict with Ktor's context
                        val stream: InputStream? = this@HostRepository.context.contentResolver.openInputStream(file.uri)
                        val bytes = stream?.readBytes() ?: ByteArray(0)
                        call.respondBytes(bytes)
                    } else {
                        call.respond(io.ktor.http.HttpStatusCode.NotFound, "File not found")
                    }
                }


                get("/info") {
                    call.respond(mapOf("status" to "active", "device" to android.os.Build.MODEL))
                }
            }
        }.start(wait = false)
    }

    fun stopServer() {
        server?.stop(1000, 5000)
        server = null
    }

    private fun getLocalFiles(): List<SharedFile> {
        val root = rootFolderUri?.let { DocumentFile.fromTreeUri(context, it) } ?: return emptyList()
        return root.listFiles().map { doc ->
            SharedFile(
                name = doc.name ?: "Unknown",
                size = doc.length(),
                isDirectory = doc.isDirectory,
                mimeType = doc.type,
                uriString = doc.uri.toString()
            )
        }
    }

    private fun findFile(name: String?): DocumentFile? {
        if (name == null) return null
        val root = rootFolderUri?.let { DocumentFile.fromTreeUri(context, it) } ?: return null
        return root.findFile(name)
    }
}


@Singleton
class ClientRepository @Inject constructor() {
    private val client = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json()
        }
    }

    suspend fun listFiles(hostIp: String, port: Int = 8080): Result<List<SharedFile>> {
        return try {
            val response: List<SharedFile> = client.get("http://$hostIp:$port/list").body()
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    suspend fun downloadFile(hostIp: String, port: Int, fileName: String): ByteArray? {
        return try {
            client.get("http://$hostIp:$port/download?name=$fileName").body()
        } catch (e: Exception) {
            null
        }
    }
}


@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

}