package com.sportsxtreme.app.domain.usecase

import com.sportsxtreme.app.common.Resource
import com.sportsxtreme.app.domain.model.User
import com.sportsxtreme.app.domain.repository.AuthRepository

class LinkEmailPasswordToPhoneUserUseCase(private val repository: AuthRepository) {
    suspend operator fun invoke(name: String, email: String, password: String): Resource<User> =
        repository.linkEmailPasswordToCurrentPhoneUser(name, email, password)
}
