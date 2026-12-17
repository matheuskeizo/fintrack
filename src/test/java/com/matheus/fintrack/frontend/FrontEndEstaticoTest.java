package com.matheus.fintrack.frontend;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Guardas do front estático (lê os arquivos como texto, sem Spring nem navegador): innerHTML, script
 * embutido, recurso externo, token persistente e import com nome de arquivo errado.
 */
class FrontEndEstaticoTest {

    private static final String RAIZ = "static/";

    // único http aceito: o namespace do SVG, que não é requisição
    private static final String NAMESPACE_SVG = "http://www.w3.org/2000/svg";

    // links da página que apontam pra rotas da API (não são arquivos de static/)
    private static final Set<String> ROTAS_DA_API = Set.of("/swagger-ui.html");

    private static final Pattern ENDERECO_EXTERNO = Pattern.compile("https?://[^\\s\"'`)]+");
    private static final Pattern IMPORTACAO = Pattern.compile(
            "(?:import\\s[^;]*?from\\s*|import\\s*\\(\\s*|import\\s+)['\"]([^'\"]+)['\"]");
    private static final Pattern REFERENCIA_NO_HTML = Pattern.compile("(?:src|href)=\"([^\"]+)\"");

    private static final List<String> APIS_PROIBIDAS = List.of(
            "innerHTML", "outerHTML", "insertAdjacentHTML", "document.write", "eval(", "new Function",
            "localStorage", "setAttribute(\"style\"", "setAttribute('style'");

    @Test
    void deveTerPaginaInicialEmPortuguesComAvisoEducacional() throws IOException {
        String html = ler("index.html");

        assertThat(html).contains("lang=\"pt-BR\"");
        assertThat(html).contains("não constituem recomendação de investimento");
    }

    @Test
    void deveRestringirOConteudoAoProprioSite() throws IOException {
        String html = ler("index.html");

        assertThat(html).contains("http-equiv=\"Content-Security-Policy\"");
        assertThat(html).contains("default-src 'self'");
        assertThat(html).contains("script-src 'self'");
        assertThat(html).contains("object-src 'none'");
        assertThat(html).contains("base-uri 'none'");
    }

    @Test
    void naoDeveTerScriptEstiloOuEventoEmLinhaNaPagina() throws IOException {
        String html = ler("index.html");

        assertThat(html).doesNotContain("<style");
        assertThat(html).doesNotContain(" style=\"");
        assertThat(html).doesNotContainPattern("<[^>]*\\son[a-z]+\\s*=");

        Matcher scripts = Pattern.compile("<script([^>]*)>").matcher(html);
        int total = 0;
        while (scripts.find()) {
            total++;
            assertThat(scripts.group(1)).contains("src=\"/js/").contains("type=\"module\"");
        }
        assertThat(total).as("scripts na página").isPositive();
    }

    @Test
    void todoArquivoReferenciadoPelaPaginaDeveExistir() throws IOException {
        Matcher referencias = REFERENCIA_NO_HTML.matcher(ler("index.html"));
        int total = 0;
        while (referencias.find()) {
            String alvo = referencias.group(1);
            if (alvo.startsWith("#") || ROTAS_DA_API.contains(alvo)) {
                continue;
            }
            total++;
            assertThat(alvo).as("referência da página").startsWith("/");
            assertThat(existe(alvo.substring(1))).as("arquivo " + alvo).isTrue();
        }
        assertThat(total).isPositive();
    }

    @Test
    void todaImportacaoDeModuloDeveApontarParaUmArquivoQueExiste() throws IOException {
        int total = 0;
        for (String arquivo : arquivosJs()) {
            Matcher importacoes = IMPORTACAO.matcher(semComentarios(ler(arquivo)));
            while (importacoes.find()) {
                total++;
                String destino = resolver(arquivo, importacoes.group(1));
                assertThat(existe(destino)).as("%s importa %s", arquivo, importacoes.group(1)).isTrue();
            }
        }
        assertThat(total).as("importações encontradas").isPositive();
    }

    @Test
    void naoDeveCarregarNadaDeFora() throws IOException {
        List<String> todos = new ArrayList<>(arquivosJs());
        todos.add("index.html");
        todos.add("css/estilo.css");

        for (String arquivo : todos) {
            Matcher enderecos = ENDERECO_EXTERNO.matcher(ler(arquivo).replace(NAMESPACE_SVG, ""));
            boolean achou = enderecos.find();
            assertThat(achou)
                    .as("endereço externo em %s: %s", arquivo, achou ? enderecos.group() : "")
                    .isFalse();
        }
    }

    @Test
    void naoDeveUsarApisQueAbremPortaParaXssOuGuardamOTokenParaSempre() throws IOException {
        for (String arquivo : arquivosJs()) {
            String codigo = semComentarios(ler(arquivo));
            for (String proibida : APIS_PROIBIDAS) {
                assertThat(codigo).as("%s não pode usar %s", arquivo, proibida).doesNotContain(proibida);
            }
        }
    }

    @Test
    void telasDevemUsarAcrescentarEmVezDeAppendDireto() throws IOException {
        // elemento.append(false) ou append(null) escreve "false"/"null" na tela; acrescentar() ignora valores vazios.
        for (String arquivo : arquivosJs()) {
            if (arquivo.startsWith("js/telas/") || arquivo.equals("js/componentes.js") || arquivo.equals("js/app.js")) {
                assertThat(semComentarios(ler(arquivo)))
                        .as("%s deve usar acrescentar() de dom.js em vez de .append(", arquivo)
                        .doesNotContain(".append(");
            }
        }
    }

    @Test
    void todoLinkDoMenuDeveTerRotaEProtecaoDeclaradasNoApp() throws IOException {
        // Esquecer de registrar a rota em app.js deixaria o link do menu "morto" (cairia em Cotações sem aviso).
        Matcher links = Pattern.compile("data-rota=\"([a-z]+)\"").matcher(ler("index.html"));
        String app = semComentarios(ler("js/app.js"));
        int total = 0;
        while (links.find()) {
            total++;
            String rota = links.group(1);
            assertThat(app).as("rota '%s' do menu em app.js", rota).containsPattern(rota + ":\\s*\\{\\s*protegida:");
            assertThat(app).as("título da rota '%s' em app.js", rota).containsPattern("(?m)^\\s*" + rota + ":\\s*'");
        }
        assertThat(total).as("links do menu").isPositive();
    }

    @Test
    void oCssNaoDeveImportarNemReferenciarArquivosDeFora() throws IOException {
        String css = ler("css/estilo.css");

        assertThat(css).doesNotContain("@import");
        assertThat(css).doesNotContainPattern("url\\(\\s*['\"]?(https?:)?//");
    }

    private static List<String> arquivosJs() throws IOException {
        List<String> caminhos = new ArrayList<>();
        for (Resource recurso : new PathMatchingResourcePatternResolver().getResources("classpath:" + RAIZ + "js/**/*.js")) {
            URI uri = recurso.getURI();
            String texto = uri.toString();
            caminhos.add(texto.substring(texto.lastIndexOf("/" + RAIZ) + 1 + RAIZ.length()));
        }
        assertThat(caminhos).as("arquivos .js do front").isNotEmpty();
        return caminhos;
    }

    private static String ler(String caminho) throws IOException {
        try (InputStream entrada = new ClassPathResource(RAIZ + caminho).getInputStream()) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static boolean existe(String caminho) {
        return new ClassPathResource(RAIZ + caminho).exists();
    }

    // resolve "./x.js" ou "../x.js" a partir da pasta do arquivo que importa
    private static String resolver(String arquivoQueImporta, String importado) {
        String pasta = arquivoQueImporta.contains("/")
                ? arquivoQueImporta.substring(0, arquivoQueImporta.lastIndexOf('/'))
                : "";
        String caminho = importado.startsWith("/") ? importado.substring(1) : (pasta.isEmpty() ? "" : pasta + "/") + importado;
        List<String> partes = new ArrayList<>();
        for (String parte : caminho.split("/")) {
            if (parte.equals("..") && !partes.isEmpty()) {
                partes.remove(partes.size() - 1);
            } else if (!parte.equals(".") && !parte.isEmpty()) {
                partes.add(parte);
            }
        }
        return String.join("/", partes);
    }

    private static String semComentarios(String codigo) {
        return codigo.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)(?<![:\"'])//.*$", "");
    }
}
