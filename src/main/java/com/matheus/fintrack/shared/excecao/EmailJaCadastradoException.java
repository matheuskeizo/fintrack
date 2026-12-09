package com.matheus.fintrack.shared.excecao;

public class EmailJaCadastradoException extends RuntimeException {

    public EmailJaCadastradoException() {
        super("Já existe um usuário cadastrado com este e-mail.");
    }
}
