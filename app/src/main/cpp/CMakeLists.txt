cmake_minimum_required(VERSION 3.22.1)
project(resonance_discord)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(discord_partner_sdk REQUIRED CONFIG)

add_library(resonance_discord SHARED discord_rich_presence.cpp)

find_library(log-lib log)

target_link_libraries(
    resonance_discord
    PRIVATE
    discord_partner_sdk::discord_partner_sdk
    ${log-lib}
)
