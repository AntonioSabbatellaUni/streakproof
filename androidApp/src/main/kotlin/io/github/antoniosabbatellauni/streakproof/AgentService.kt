package io.github.antoniosabbatellauni.streakproof

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respond
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStatelessStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.serialization.json.JsonObject
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate

private const val PORT = 8765
private const val CHANNEL = "agent"
private const val NOTIFICATION = -1 // habits use their positive id
private const val ACTION_STOP = "stop"

// 16 of these are 79 random bits, still short enough to type on the computer. Look-alikes are left out.
private const val KEY_LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"

/** MCP server for an agent on the user's own network. It runs only while the user keeps it on, and every request needs the key. */
class AgentService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var server: EmbeddedServer<*, *>? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        if (server == null) scope.launch {
            val created = create(key(this@AgentService))
            server = created
            try {
                withContext(Dispatchers.IO) { created.start(wait = false) }
                running = true
            } catch (e: IOException) { // the port is taken
                Log.e("StreakProof", "Agent access not started", e)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        server?.let { Thread { it.stop(0, 500) }.start() }
        super.onDestroy()
    }

    private fun create(key: String) = embeddedServer(CIO, host = "0.0.0.0", port = PORT) {
        val expected = "Bearer $key".toByteArray()
        intercept(ApplicationCallPipeline.Plugins) {
            val given = call.request.headers[HttpHeaders.Authorization].orEmpty().toByteArray()
            if (!MessageDigest.isEqual(given, expected)) {
                call.respond(HttpStatusCode.Unauthorized)
                finish()
            }
        }
        // The host check only knows localhost. The key already stops web pages that guess the address.
        mcpStatelessStreamableHttp(enableDnsRebindingProtection = false) { mcp() }
    }

    private fun mcp() = Server(
        Implementation("StreakProof", packageManager.getPackageInfo(packageName, 0).versionName ?: "dev"),
        ServerOptions(ServerCapabilities(tools = ServerCapabilities.Tools())),
    ).apply {
        for (tool in agentTools) {
            addTool(tool.name, tool.description, ToolSchema(properties = tool.properties, required = tool.required)) { request ->
                withContext(Dispatchers.Main) { run(tool, request.arguments ?: JsonObject(emptyMap())) }
            }
        }
    }

    private fun run(tool: AgentTool, arguments: JsonObject): CallToolResult {
        val store = HabitStore.get(this)
        return try {
            val answer = tool.run(arguments, store.habits.orEmpty(), LocalDate.now().toKotlinLocalDate())
            answer.habits?.let {
                store.write(it)
                Reminders(this).refresh(it)
            }
            CallToolResult(listOf(TextContent(answer.text)))
        } catch (e: IllegalArgumentException) {
            CallToolResult(listOf(TextContent(e.message ?: "Wrong arguments")), isError = true)
        } catch (e: IOException) {
            Log.e("StreakProof", "Habits not saved", e)
            CallToolResult(listOf(TextContent("Not saved: the phone storage failed")), isError = true)
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.agent), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0, Intent(this, AgentService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(getString(R.string.agent_on))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_reminder), getString(R.string.agent_stop), stop).build())
            .build()
    }

    companion object {
        var running by mutableStateOf(false)
            private set

        private fun prefs(context: Context) = context.getSharedPreferences("agent", 0)

        fun key(context: Context): String = prefs(context).getString("key", null)
            ?: SecureRandom().let { random -> List(4) { List(4) { KEY_LETTERS[random.nextInt(KEY_LETTERS.length)] }.joinToString("") }.joinToString("-") }
                .also { prefs(context).edit().putString("key", it).apply() }

        fun forgetKey(context: Context) = prefs(context).edit().remove("key").apply()

        /** Private network addresses. A VPN such as Tailscale (100.64.0.0/10) first: it also works away from home. */
        fun addresses(): List<String> = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress || isShared(it) }.sortedByDescending(::isShared)
            .map { "http://${it.hostAddress}:$PORT/mcp" }

        private fun isShared(a: Inet4Address) = a.address[0].toInt() == 100 && (a.address[1].toInt() and 0xC0) == 64
    }
}
