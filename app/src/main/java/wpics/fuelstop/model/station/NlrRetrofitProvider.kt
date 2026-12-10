/**
 * David Kohorn
 */
package wpics.fuelstop.model.station

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import wpics.fuelstop.BuildConfig

/** Builds the networking stack for the NLR station API (same pattern as the sample's RetrofitProvider). */
object NlrRetrofitProvider {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val client = OkHttpClient.Builder()
        // Logging comes first so it sees the request BEFORE the key is added,
        // which keeps the API key out of Logcat.
        .addInterceptor(logging)
        .addInterceptor { chain ->
            val request = chain.request()
            val url = request.url.newBuilder()
                .addQueryParameter("api_key", BuildConfig.STATIONS_API_KEY)
                .build()
            chain.proceed(request.newBuilder().url(url).build())
        }
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://developer.nlr.gov/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val api: NlrStationApi = retrofit.create(NlrStationApi::class.java)
}
