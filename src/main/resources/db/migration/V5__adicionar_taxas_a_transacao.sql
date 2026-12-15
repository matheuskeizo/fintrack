-- corretagem e taxas da operação (R$); as transações antigas ficam com 0
ALTER TABLE transacao ADD COLUMN taxas NUMERIC(19, 4) NOT NULL DEFAULT 0;
ALTER TABLE transacao ADD CONSTRAINT ck_transacao_taxas CHECK (taxas >= 0);
