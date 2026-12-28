package com.example.data.sheets

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

sealed interface SheetsAuthOutcome {
    data class Authorized(val accessToken: String) : SheetsAuthOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : SheetsAuthOutcome
    data class Error(val message: String) : SheetsAuthOutcome
}

object GoogleSheetsAuthHelper {
    const val SHEETS_SCOPE = "https://www.googleapis.com/auth/spreadsheets"

    suspend fun requestSheetsAccess(activity: Activity): SheetsAuthOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(SHEETS_SCOPE)))
                .build()
            val result: AuthorizationResult = Identity.getAuthorizationClient(activity)
                .authorize(request)
                .await()
            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                if (pendingIntent != null) {
                    SheetsAuthOutcome.NeedsResolution(pendingIntent)
                } else {
                    SheetsAuthOutcome.Error("Не удалось открыть окно разрешения Google.")
                }
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    SheetsAuthOutcome.Authorized(token)
                } else {
                    SheetsAuthOutcome.Error("Google не вернул токен доступа к Таблицам.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val details = e.localizedMessage
            val hint = "Проверьте, что Google Sheets API включён в Google Cloud, scope https://www.googleapis.com/auth/spreadsheets добавлен в OAuth consent screen, а аккаунт — в Test users (если приложение в Testing)."
            SheetsAuthOutcome.Error(
                if (details.isNullOrBlank()) hint else "$details\n\n$hint"
            )
        }
    }

    fun extractTokenFromIntent(context: Context, data: Intent?): SheetsAuthOutcome {
        if (data == null) return SheetsAuthOutcome.Error("Доступ к Google Таблицам отменён.")
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                SheetsAuthOutcome.Authorized(token)
            } else {
                SheetsAuthOutcome.Error("Не удалось получить токен доступа.")
            }
        } catch (e: Exception) {
            SheetsAuthOutcome.Error(e.localizedMessage ?: "Ошибка обработки ответа Google.")
        }
    }
}
