package com.nex.assistant.domain

/** Distinct visual states for the NEX Orb. */
enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    EXECUTING,
    SPEAKING,
    INTERRUPTED,
    ERROR,
    OFFLINE,
}
