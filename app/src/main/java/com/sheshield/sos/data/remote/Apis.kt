package com.sheshield.sos.data.remote

import com.sheshield.sos.BuildConfig
import com.sheshield.sos.data.remote.dto.ReverseGeocodeResponse
import com.sheshield.sos.data.remote.dto.SosAlertRequest
import com.sheshield.sos.data.remote.dto.SosAlertResponse
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

/** SYLLABUS: Retrofit POST with a JSON body; URL is configurable at runtime (@Url). */
interface AlertApi {
    @POST
    suspend fun sendAlert(@Url url: String, @Body body: SosAlertRequest): Response<SosAlertResponse>
}

/** SYLLABUS: Retrofit multipart upload (photos / video / audio evidence). */
interface EvidenceApi {
    @Multipart
    @POST
    suspend fun upload(
        @Url url: String,
        @Part("event_id") eventId: RequestBody,
        @Part files: List<MultipartBody.Part>,
    ): Response<ResponseBody>
}

/** SYLLABUS: Retrofit GET with query parameters, JSON parsed into DTOs by Gson. */
interface GeocodeApi {
    @GET("reverse")
    suspend fun reverse(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("format") format: String = "jsonv2",
        @Query("zoom") zoom: Int = 17,
    ): ReverseGeocodeResponse
}

object NetworkModule {

    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS) // video uploads on slow mobile data
            .addInterceptor { chain ->
                // Nominatim's usage policy requires an identifying User-Agent.
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "SheShield-Android/${BuildConfig.VERSION_NAME}")
                        .build()
                )
            }
            .apply {
                if (BuildConfig.DEBUG) {
                    // HEADERS, not BODY: logging a video upload body would flood Logcat.
                    addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.HEADERS })
                }
            }
            .build()
    }

    private fun retrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttp)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val alertApi: AlertApi by lazy { retrofit("https://httpbin.org/").create(AlertApi::class.java) }
    val evidenceApi: EvidenceApi by lazy { retrofit("https://httpbin.org/").create(EvidenceApi::class.java) }
    val geocodeApi: GeocodeApi by lazy { retrofit("https://nominatim.openstreetmap.org/").create(GeocodeApi::class.java) }
}
