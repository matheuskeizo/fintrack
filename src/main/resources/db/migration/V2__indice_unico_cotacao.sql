DELETE FROM cotacao duplicada
USING cotacao mantida
WHERE duplicada.ativo_id = mantida.ativo_id
  AND duplicada.cotado_em = mantida.cotado_em
  AND duplicada.fonte = mantida.fonte
  AND duplicada.id > mantida.id;

CREATE UNIQUE INDEX uk_cotacao_ativo_cotado_em_fonte ON cotacao (ativo_id, cotado_em, fonte);
