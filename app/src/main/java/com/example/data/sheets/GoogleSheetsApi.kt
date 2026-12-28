package com.example.data.sheets

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class SpreadsheetResponse(
    @Json(name = "spreadsheetId") val spreadsheetId: String? = null,
    @Json(name = "spreadsheetUrl") val spreadsheetUrl: String? = null,
    @Json(name = "properties") val properties: SpreadsheetProperties? = null,
    @Json(name = "sheets") val sheets: List<SheetMeta>? = null,
)

@JsonClass(generateAdapter = true)
data class SpreadsheetProperties(
    @Json(name = "title") val title: String? = null,
)

@JsonClass(generateAdapter = true)
data class SheetMeta(
    @Json(name = "properties") val properties: SheetProperties? = null,
)

@JsonClass(generateAdapter = true)
data class SheetProperties(
    @Json(name = "sheetId") val sheetId: Int? = null,
    @Json(name = "title") val title: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateSpreadsheetRequest(
    @Json(name = "properties") val properties: SpreadsheetProperties,
    @Json(name = "sheets") val sheets: List<SheetMeta>,
)

@JsonClass(generateAdapter = true)
data class ValueRangeResponse(
    @Json(name = "range") val range: String? = null,
    @Json(name = "values") val values: List<List<String>>? = null,
)

@JsonClass(generateAdapter = true)
data class ValueRangeRequest(
    @Json(name = "range") val range: String? = null,
    @Json(name = "majorDimension") val majorDimension: String = "ROWS",
    @Json(name = "values") val values: List<List<String>>,
)

@JsonClass(generateAdapter = true)
data class BatchUpdateSpreadsheetRequest(
    @Json(name = "requests") val requests: List<BatchSheetRequest>,
)

@JsonClass(generateAdapter = true)
data class BatchSheetRequest(
    @Json(name = "addSheet") val addSheet: AddSheetRequest? = null,
)

@JsonClass(generateAdapter = true)
data class AddSheetRequest(
    @Json(name = "properties") val properties: SheetProperties,
)

@JsonClass(generateAdapter = true)
data class ClearValuesRequest(
    @Json(name = "range") val range: String? = null,
)

interface GoogleSheetsApi {
    @POST("v4/spreadsheets")
    suspend fun createSpreadsheet(
        @Header("Authorization") bearerToken: String,
        @Body body: CreateSpreadsheetRequest,
    ): SpreadsheetResponse

    @GET("v4/spreadsheets/{spreadsheetId}")
    suspend fun getSpreadsheetMetadata(
        @Header("Authorization") bearerToken: String,
        @Path("spreadsheetId") spreadsheetId: String,
        @Query("fields") fields: String = "spreadsheetId,properties.title,sheets.properties(sheetId,title)",
    ): SpreadsheetResponse

    @POST("v4/spreadsheets/{spreadsheetId}:batchUpdate")
    suspend fun batchUpdateSpreadsheet(
        @Header("Authorization") bearerToken: String,
        @Path("spreadsheetId") spreadsheetId: String,
        @Body body: BatchUpdateSpreadsheetRequest,
    ): SpreadsheetResponse

    @GET("v4/spreadsheets/{spreadsheetId}/values/{range}")
    suspend fun getValues(
        @Header("Authorization") bearerToken: String,
        @Path(value = "spreadsheetId") spreadsheetId: String,
        @Path(value = "range", encoded = true) range: String,
    ): ValueRangeResponse

    @PUT("v4/spreadsheets/{spreadsheetId}/values/{range}")
    suspend fun updateValues(
        @Header("Authorization") bearerToken: String,
        @Path(value = "spreadsheetId") spreadsheetId: String,
        @Path(value = "range", encoded = true) range: String,
        @Query("valueInputOption") valueInputOption: String = "USER_ENTERED",
        @Body body: ValueRangeRequest,
    ): ValueRangeResponse

    @POST("v4/spreadsheets/{spreadsheetId}/values/{range}:clear")
    suspend fun clearValues(
        @Header("Authorization") bearerToken: String,
        @Path(value = "spreadsheetId") spreadsheetId: String,
        @Path(value = "range", encoded = true) range: String,
        @Body body: ClearValuesRequest = ClearValuesRequest(),
    ): ValueRangeResponse

    companion object {
        private const val BASE_URL = "https://sheets.googleapis.com/"

        fun create(): GoogleSheetsApi {
            val logging = HttpLoggingInterceptor().apply {
                // Keep BASIC so Authorization headers are never logged
                level = HttpLoggingInterceptor.Level.BASIC
            }
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()
            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GoogleSheetsApi::class.java)
        }
    }
}
