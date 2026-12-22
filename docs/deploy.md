# Deploy

Não fiz deploy, então o que segue é o que eu faria, não algo que testei. A opção que mais combina com o projeto (jobs agendados, Postgres e Redis) é uma VM sempre ligada rodando o mesmo `docker compose up -d --build` (o nível "Always Free" da Oracle Cloud é uma possibilidade; confira os limites atuais na documentação deles). Antes de subir:

1. Gerar um `JWT_SECRET` e uma senha de banco novos, nunca reaproveitar os locais.
2. Abrir para a internet só a porta da API; o compose já prende Postgres, Redis e Mailpit em `127.0.0.1`.
3. Usar HTTPS. Se houver proxy reverso, ele precisa repassar o upgrade de WebSocket em `/ws/cotacoes` e manter o `Host` original (o servidor só aceita a mesma origem). Também defina `SERVER_FORWARDHEADERSSTRATEGY=native` no `.env`: sem isso, o limite de requisições enxerga todo mundo com o IP do proxy. Só use com um proxy na frente, porque o cabeçalho pode ser forjado por quem acessa a API direto. Não testei com proxy.
4. O Mailpit não envia e-mail de verdade. Para alertas reais, apontar `SPRING_MAIL_*` para um SMTP de verdade (e listar essas variáveis no `environment` do serviço `app`).

O plano grátis do Render serve só para demonstração: o serviço dorme sem uso (e os jobs param), o Postgres grátis expira e a saída SMTP nas portas comuns é bloqueada.
