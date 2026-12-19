cmake_minimum_required(VERSION 3.22.1)

project(xbox360presence)

add_library(
    xbox360presence
    SHARED
    native-lib.cpp
)

find_package(discord_partner_sdk REQUIRED CONFIG)

target_link_libraries(
    xbox360presence
    discord_partner_sdk::discord_partner_sdk
    android
    log
)
