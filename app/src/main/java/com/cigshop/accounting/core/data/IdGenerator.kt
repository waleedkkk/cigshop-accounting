package com.cigshop.accounting.core.data

import java.util.UUID

object IdGenerator {
    fun newId(prefix: String = ""): String {
        val uuid = UUID.randomUUID().toString()
        return if (prefix.isBlank()) uuid else "$prefix-$uuid"
    }
}
