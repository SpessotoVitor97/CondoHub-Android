package com.condohub.android.domain

sealed class AppError(message: String, val recoverySuggestion: String) : Exception(message) {
    class Network(detail: String) : AppError(
        "Erro de rede: $detail", "Verifique sua conexão com a internet e tente novamente.",
    )
    class Data(detail: String) : AppError("Erro de dados: $detail", "Tente recarregar os dados.")
    class Validation(detail: String) : AppError(
        "Erro de validação: $detail", "Verifique os dados informados e tente novamente.",
    )
    class Authentication(detail: String) : AppError("Erro de autenticação: $detail", "Faça login novamente.")
    class Unavailable(detail: String) : AppError(detail, "Entre em contato com a administração do condomínio.")
    class Unknown(detail: String) : AppError(
        "Erro desconhecido: $detail", "Se o problema persistir, entre em contato com o suporte.",
    )
}
