package com.example.limbuszhcn

import com.example.limbuszhcn.update.MissingTranslationArchive

/** Keep both failures for diagnostics. Only fixed messages belong in the launcher. */
internal class TranslationPreparationFailure(remote: Exception, cached: Exception?) : IllegalStateException(
    remote.updateFailureLabel() + when (cached) {
        null -> "，本地汉化未更新"
        is MissingTranslationArchive -> "，本机还没有下载零协汉化包"
        else -> "，本地汉化未能通过校验或激活"
    }, remote
) {
    init { if (cached != null) addSuppressed(cached) }
}

private fun Throwable.updateFailureLabel(): String = when (this) {
    is com.example.limbuszhcn.tracking.ProjectFetchException -> when (issue) {
        com.example.limbuszhcn.tracking.ProjectIssue.RateLimited -> "GitHub 限流等待中"
        com.example.limbuszhcn.tracking.ProjectIssue.InvalidData -> "汉化发布信息格式异常"
        com.example.limbuszhcn.tracking.ProjectIssue.Restricted -> "GitHub 拒绝了汉化更新请求"
        com.example.limbuszhcn.tracking.ProjectIssue.Unavailable -> "汉化发布服务暂不可用"
        com.example.limbuszhcn.tracking.ProjectIssue.Network -> "汉化更新连接失败"
    }
    is java.io.InterruptedIOException -> "更新检查超时"
    is com.example.limbuszhcn.update.TranslationProtocolException -> "汉化发布信息格式异常"
    is com.example.limbuszhcn.update.DownloadValidationException -> "汉化包校验失败"
    is com.example.limbuszhcn.update.ArchiveValidationException -> "汉化包内容无效"
    is java.nio.file.FileSystemException -> "汉化文件读写失败"
    is java.io.IOException -> "更新连接失败"
    else -> "汉化更新未完成"
}
