package com.spring.ApiSystem.domain.recomendacaotreino.exception;

import com.spring.ApiSystem.shared.exception.CustomApiException;
import org.springframework.http.HttpStatus;

public class RecomendacaoTreinoIndisponivelException extends CustomApiException {
    public RecomendacaoTreinoIndisponivelException(Throwable causa) {
        super(
                "Este serviço não está disponível no momento",
                HttpStatus.SERVICE_UNAVAILABLE,
                causa
        );
    }
}
