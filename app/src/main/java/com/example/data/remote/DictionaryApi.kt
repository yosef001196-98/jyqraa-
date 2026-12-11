package com.example.data.remote

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class DictionaryEntryDto(
    val word: String? = null,
    val phonetic: String? = null,
    val phonetics: List<PhoneticDto>? = null,
    val meanings: List<MeaningDto>? = null,
)

@JsonClass(generateAdapter = true)
data class PhoneticDto(
    val text: String? = null,
    val audio: String? = null,
)

@JsonClass(generateAdapter = true)
data class MeaningDto(
    val partOfSpeech: String? = null,
    val definitions: List<DefinitionDto>? = null,
)

@JsonClass(generateAdapter = true)
data class DefinitionDto(
    val definition: String? = null,
    val example: String? = null,
)

@JsonClass(generateAdapter = true)
data class MyMemoryResponseDto(
    val responseData: MyMemoryDataDto? = null,
)

@JsonClass(generateAdapter = true)
data class MyMemoryDataDto(
    val translatedText: String? = null,
)

interface DictionaryApiService {
    @GET("api/v2/entries/en/{word}")
    suspend fun lookupWord(@Path("word") word: String): List<DictionaryEntryDto>
}

interface MyMemoryTranslateService {
    @GET("get")
    suspend fun translateEnToAr(
        @Query("q") query: String,
        @Query("langpair") langPair: String = "en|ar",
    ): MyMemoryResponseDto
}

data class WordLookupResult(
    val word: String,
    val phonetic: String?,
    val partOfSpeech: String?,
    val englishDefinition: String?,
    val exampleSentence: String?,
    val arabicMeaning: String?,
    val fromCache: Boolean = false,
)

/** The Arabic for one whole line, plus what happened when we tried to get it. */
data class LineTranslationResult(
    val sourceText: String,
    val arabicText: String?,
    val fromCache: Boolean = false,
    /** No translation and the phone could not reach the service: the line needs a connection once. */
    val needsNetwork: Boolean = false,
)

object DictionaryNetworkModule {

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    val dictionaryApi: DictionaryApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.dictionaryapi.dev/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(DictionaryApiService::class.java)
    }

    /** Egyptian sentence translation through the app's own proxy. No key in the APK. */
    val egyptianProxy: EgyptianTranslationProxy by lazy { EgyptianTranslationProxy() }

    val translateApi: MyMemoryTranslateService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.mymemory.translated.net/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(MyMemoryTranslateService::class.java)
    }
}
