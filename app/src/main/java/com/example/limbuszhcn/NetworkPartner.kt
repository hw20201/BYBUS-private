package com.example.limbuszhcn

import com.example.limbuszhcn.selfupdate.AppUpdateStorageException
import com.example.limbuszhcn.selfupdate.UpdateHttpException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import javax.net.ssl.SSLException

internal object NetworkPartner {
    const val PAGE = "network-partner"
    const val NAME = "网络连接帮助"
    val steps = listOf(
        NetworkHelpStep("检查网络", "确认设备可以联网，必要时切换 Wi-Fi 或移动网络后重试。"),
        NetworkHelpStep("等待后重试", "服务器维护、网络拥堵或下载超时可能暂时影响连接，稍后返回原页面重试。"),
        NetworkHelpStep("保留故障记录", "多次失败时，在「维护与关于」导出诊断，反馈时附上发生时间和操作步骤。")
    )

    // An interrupted process, a detached display, a rejected request or a
    // failed integrity check must keep its own recovery path.
    fun connectionFailed(error: Throwable): Boolean {
        val causes = generateSequence(error) { it.cause }.take(8).toList()
        if (causes.any { it is CancellationException || it is SSLException || it is SecurityException ||
                it is AppUpdateStorageException }) return false
        causes.filterIsInstance<UpdateHttpException>().firstOrNull()?.let {
            return it.retryAfterMillis <= 0 && it.status in setOf(408, 502, 504)
        }
        return causes.any { cause ->
            when (cause) {
                is UnknownHostException, is SocketTimeoutException, is ConnectException, is NoRouteToHostException -> true
                is SocketException -> listOf("connection reset", "network is unreachable", "connection refused",
                    "software caused connection abort", "failed to connect").any {
                    cause.message.orEmpty().contains(it, ignoreCase = true)
                }
                else -> listOf("网络不可用", "网络连接失败", "网络连接超时", "无法连接服务器",
                    "下载超时", "请求超时", "无法解析域名").any { cause.message.orEmpty().startsWith(it) }
            }
        }
    }
}

internal enum class PartnerTip(val text: String) {
    Download("下载缓慢或失败？查看网络排查步骤。"),
    Connection("连接不稳定？查看网络连接帮助。"),
    Manual("网络连接帮助")
}

internal data class NetworkHelpStep(val title: String, val detail: String)
