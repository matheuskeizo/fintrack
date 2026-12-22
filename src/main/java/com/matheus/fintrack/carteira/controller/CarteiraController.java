package com.matheus.fintrack.carteira.controller;

import java.security.Principal;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.matheus.fintrack.carteira.dto.ExtratoResponse;
import com.matheus.fintrack.carteira.dto.ImpostoAnualResponse;
import com.matheus.fintrack.carteira.dto.PosicaoResponse;
import com.matheus.fintrack.carteira.dto.ResumoResponse;
import com.matheus.fintrack.carteira.dto.TransacaoRequest;
import com.matheus.fintrack.carteira.dto.TransacaoResponse;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.service.CarteiraService;
import com.matheus.fintrack.carteira.service.ExtratoService;
import com.matheus.fintrack.carteira.service.ImpostoService;
import com.matheus.fintrack.carteira.service.TransacaoService;
import com.matheus.fintrack.config.OpenApiConfig;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.dto.ProblemaResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/carteira")
@Tag(name = OpenApiConfig.TAG_CARTEIRA)
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_JWT)
public class CarteiraController {

    private final TransacaoService transacaoService;
    private final CarteiraService carteiraService;
    private final ExtratoService extratoService;
    private final ImpostoService impostoService;

    public CarteiraController(
            TransacaoService transacaoService,
            CarteiraService carteiraService,
            ExtratoService extratoService,
            ImpostoService impostoService) {
        this.transacaoService = transacaoService;
        this.carteiraService = carteiraService;
        this.extratoService = extratoService;
        this.impostoService = impostoService;
    }

    @Operation(
            summary = "Registrar uma compra ou venda",
            description = "Registra a transação e recalcula a posição pelo preço médio. A resposta já traz a posição "
                    + "resultante. Só aceita ações e FIIs, com quantidade inteira e data que não seja futura.")
    @ApiResponse(responseCode = "201", description = "Transação registrada")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS, CORPO_INVALIDO, PARAMETRO_INVALIDO ou TICKER_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "404", description = "ATIVO_NAO_ENCONTRADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "422", description = "VENDA_ACIMA_DA_POSICAO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "503", description = "PROVEDOR_INDISPONIVEL",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @PostMapping("/transacoes")
    @ResponseStatus(HttpStatus.CREATED)
    public TransacaoResponse registrar(Principal principal, @Valid @RequestBody TransacaoRequest request) {
        return transacaoService.registrar(usuarioId(principal), request);
    }

    @Operation(
            summary = "Corrigir uma transação",
            description = "Substitui os dados da transação e recalcula a posição. O ativo não pode mudar: para isso, "
                    + "exclua a transação e registre outra. A correção é recusada se deixar alguma venda sem saldo.")
    @ApiResponse(responseCode = "200", description = "Transação corrigida")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS, CORPO_INVALIDO, PARAMETRO_INVALIDO ou TICKER_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "404", description = "TRANSACAO_NAO_ENCONTRADA",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "422", description = "VENDA_ACIMA_DA_POSICAO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @PutMapping("/transacoes/{id}")
    public TransacaoResponse corrigir(
            Principal principal,
            @Parameter(description = "Identificador da transação", example = "10")
            @PathVariable Long id,
            @Valid @RequestBody TransacaoRequest request) {
        return transacaoService.corrigir(usuarioId(principal), id, request);
    }

    @Operation(
            summary = "Excluir uma transação",
            description = "Remove a transação e recalcula a posição. É recusada se deixar alguma venda sem saldo.")
    @ApiResponse(responseCode = "204", description = "Transação excluída")
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "404", description = "TRANSACAO_NAO_ENCONTRADA",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "422", description = "VENDA_ACIMA_DA_POSICAO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @DeleteMapping("/transacoes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(
            Principal principal,
            @Parameter(description = "Identificador da transação", example = "10")
            @PathVariable Long id) {
        transacaoService.excluir(usuarioId(principal), id);
    }

    @Operation(
            summary = "Listar as posições abertas",
            description = "Posições com quantidade maior que zero, em ordem alfabética de ticker, valorizadas pela "
                    + "cotação atual. Se não houver cotação de um ativo, os campos de valor dele vêm nulos.")
    @ApiResponse(responseCode = "200", description = "Página de posições")
    @ApiResponse(responseCode = "400", description = "PARAMETRO_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping
    public PaginaResponse<PosicaoResponse> listar(
            Principal principal,
            @Parameter(description = "Número da página, começando em 0")
            @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Itens por página, de 1 a 100")
            @RequestParam(defaultValue = "20") int tamanho) {
        return carteiraService.listar(usuarioId(principal), pagina, tamanho);
    }

    @Operation(
            summary = "Resumo da carteira",
            description = "Total investido, valor atual e lucro (realizado e não realizado) em reais e em dólares. "
                    + "O dólar usa a cotação atual (US$ = R$ ÷ cotação).")
    @ApiResponse(responseCode = "200", description = "Resumo calculado")
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping("/resumo")
    public ResumoResponse resumo(Principal principal) {
        return carteiraService.resumo(usuarioId(principal));
    }

    @Operation(
            summary = "Histórico de transações",
            description = "Compras e vendas do usuário, da mais recente para a mais antiga, com filtros opcionais. "
                    + "Cada venda traz quanto se pagou (preço médio e custo), quanto entrou e o lucro. O `resumo` soma "
                    + "todas as transações que passaram pelos filtros, não só as da página.")
    @ApiResponse(responseCode = "200", description = "Histórico e totais")
    @ApiResponse(responseCode = "400", description = "PARAMETRO_INVALIDO ou TICKER_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping("/transacoes")
    public ExtratoResponse extrato(
            Principal principal,
            @Parameter(description = "Só as transações deste ativo", example = "PETR4")
            @RequestParam(required = false) String ticker,
            @Parameter(description = "COMPRA ou VENDA")
            @RequestParam(required = false) TipoTransacao tipo,
            @Parameter(description = "Data inicial (inclusive), AAAA-MM-DD", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @Parameter(description = "Data final (inclusive), AAAA-MM-DD", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @Parameter(description = "Número da página, começando em 0")
            @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Itens por página, de 1 a 100")
            @RequestParam(defaultValue = "20") int tamanho) {
        return extratoService.extrato(usuarioId(principal), ticker, tipo, de, ate, pagina, tamanho);
    }

    @Operation(
            summary = "Imposto de renda estimado, mês a mês",
            description = "Estimativa EDUCATIVA do imposto sobre as vendas do ano: ações com 15% e isenção quando as vendas do "
                    + "mês somam até R$ 20.000, FIIs com 20% e sem isenção, com compensação de prejuízo dentro de cada "
                    + "modalidade. Day trade só é sinalizado. Não substitui o cálculo oficial nem um contador.")
    @ApiResponse(responseCode = "200", description = "Estimativa dos meses do ano que tiveram vendas")
    @ApiResponse(responseCode = "400", description = "PARAMETRO_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping("/impostos")
    public ImpostoAnualResponse impostos(
            Principal principal,
            @Parameter(description = "Ano das vendas. Sem ele, usa o ano atual", example = "2026")
            @RequestParam(required = false) Integer ano) {
        return impostoService.apurar(usuarioId(principal), ano);
    }

    private Long usuarioId(Principal principal) {
        return Long.valueOf(principal.getName());
    }
}
