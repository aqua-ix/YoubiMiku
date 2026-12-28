package companion.core

enum class Role { USER, ASSISTANT }

data class Message(val role: Role, val text: String)
