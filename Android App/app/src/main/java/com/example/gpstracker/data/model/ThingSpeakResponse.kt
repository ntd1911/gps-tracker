package com.example.gpstracker.data.model

import com.google.gson.annotations.SerializedName

data class ThingSpeakResponse(
    @SerializedName("channel")
    val channel: ThingSpeakChannel? = null,
    @SerializedName("feeds")
    val feeds: List<ThingSpeakFeed>? = null
)

data class ThingSpeakChannel(
    @SerializedName("id")
    val id: Long? = null,
    @SerializedName("name")
    val name: String? = null
)

data class ThingSpeakFeed(
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("entry_id")
    val entryId: Long? = null,
    @SerializedName("field1")
    val field1: String? = null,
    @SerializedName("field2")
    val field2: String? = null,
    @SerializedName("field3")
    val field3: String? = null,
    @SerializedName("field4")
    val field4: String? = null
)
