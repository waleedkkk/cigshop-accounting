package com.cigshop.accounting.core.auth

data class UserAccount(
    val id: String,
    val name: String,
    val phone: String,
    val password: String,
    val role: String,  // "سوبر أدمن" | "مدير" | "بائع" | "مشاهد"
    val ownerPhone: String = ""  // tenant identifier — super admin's phone
)

/** Result of attempting to load users on app start */
enum class AuthStartState {
    HAS_USERS,      // Users found locally or pulled from Supabase → show login
    NEEDS_INTERNET, // No local users, Supabase unreachable → force internet connection
    FIRST_SETUP     // No local users, Supabase reachable but empty → registration/setup
}
