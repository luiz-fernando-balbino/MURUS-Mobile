package com.luizfb.myapplication.backup

import android.Manifest
import android.os.Build

/** Permissões do backup, que mudam a cada versão do Android. */
object BackupPermissions {

    /** Permissões de mídia a pedir ao ligar o backup. */
    fun media(sdk: Int = Build.VERSION.SDK_INT): List<String> = when {
        // Android 14+: o usuário pode liberar só algumas fotos (acesso parcial).
        sdk >= 34 -> listOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        sdk >= 33 -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** Notificação do backup em andamento (Android 13+); não é obrigatória. */
    fun notifications(sdk: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdk >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()

    /** Quanto o Android deixa o app ver das fotos e vídeos. */
    fun accessLevel(sdk: Int = Build.VERSION.SDK_INT, isGranted: (String) -> Boolean): MediaAccess = when {
        sdk >= 34 -> when {
            isGranted(Manifest.permission.READ_MEDIA_IMAGES) || isGranted(Manifest.permission.READ_MEDIA_VIDEO) ->
                MediaAccess.FULL
            isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> MediaAccess.PARTIAL
            else -> MediaAccess.NONE
        }
        hasMediaAccess(sdk, isGranted) -> MediaAccess.FULL
        else -> MediaAccess.NONE
    }

    /** Tem acesso a pelo menos parte das fotos ou vídeos? */
    fun hasMediaAccess(sdk: Int = Build.VERSION.SDK_INT, isGranted: (String) -> Boolean): Boolean =
        media(sdk).any(isGranted)
}
