package com.mudita.map.common.maps

data class MapUpdateInfo(
    val basename: String,
    val localVersion: Long,
    val remoteVersion: Long,
)
