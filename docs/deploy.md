# Deploy

O projeto roda numa VM Linux com Docker. O `docker-compose.prod.yml` completa o compose normal: coloca o Caddy na frente com HTTPS automático, fecha a porta da API para fora e troca o Mailpit por um SMTP de verdade.

Testei essa configuração na minha máquina (HTTPS, WebSocket, limite por IP e e-mail com TLS), mas ainda não num servidor.

## O que precisa

- uma VM ligada o tempo todo, com 2 GB de RAM (a API sozinha usa perto de 600 MB) e as portas 80 e 443 abertas
- um domínio ou subdomínio apontando para o IP dela
- usuário e senha de um SMTP que aceite STARTTLS, em geral na porta 587

Planos grátis que dormem sem uso não servem, porque os jobs de coleta e de alerta param junto.

## Passo a passo

Na VM, com Docker e Compose 2.24.4 ou mais novo:

```bash
git clone https://github.com/matheuskeizo/fintrack.git
cd fintrack
cp .env.example .env
```

No `.env`, preencha o bloco do deploy e gere uma senha de banco e um `JWT_SECRET` novos (`openssl rand -base64 48`), diferentes dos locais. Depois:

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
```

O Caddy pede o certificado sozinho, desde que o domínio já aponte para a VM. Para conferir, abra `https://SEU-DOMINIO/actuator/health`, que deve responder `UP`.

Para atualizar, `git pull` e o mesmo comando.

## Cuidados

- O cadastro não confirma o e-mail. Alguém pode usar o endereço de outra pessoa e fazer o sistema mandar alertas para ela, então numa demonstração pública vale acompanhar os envios.
- A cota da brapi é uma só para todos os visitantes.
- O banco fica num volume da VM, sem backup automático.
- Não rode mais de uma instância da API: as conexões do WebSocket ficam na memória.
