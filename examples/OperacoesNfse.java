import br.com.digisan.model.Digisan;
import br.com.digisan.model.DigisanException;
import br.com.digisan.model.DigisanRequest;
import br.com.digisan.model.DigisanResponse;
import br.com.digisan.model.RestClient;
import br.com.digisan.model.nfse.CodigoCancelamento;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Exemplos de operações; inicialize Digisan com a API key antes de usá-los. */
public class OperacoesNfse {
    public static JsonObject consultar(String id) throws DigisanException {
        return new DigisanRequest("GET", "/nfse/" + id).execute();
    }

    public static JsonObject cancelar(String id, CodigoCancelamento codigo, String motivo)
            throws DigisanException {
        DigisanRequest request = new DigisanRequest("POST", "/nfse/" + id + "/cancelar");
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("codigo", codigo.getCodigo());
        parametros.put("motivo", motivo);
        request.setParameters(parametros);
        return request.execute();
    }

    public static JsonObject cadastrarWebhook(String url, String segredo) throws DigisanException {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("url", url);
        parametros.put("method", "POST");
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer " + segredo);
        parametros.put("headers", headers);

        // RestClient permite verificar o HTTP 201 sem passar por DigisanRequest.
        DigisanResponse resposta = new RestClient("POST", Digisan.fullApiUrl("/webhook"), parametros).execute();
        if (resposta.getCode() != 201) {
            // Preserva o corpo também no formato novo {codigo, mensagem}.
            throw new DigisanException(resposta.getCode(), Digisan.fullApiUrl("/webhook"),
                    "POST", String.valueOf(resposta.getBody()));
        }
        return resposta.getBody().getAsJsonObject();
    }

    public static void baixar(String id, String formato, Path destino) throws IOException {
        if (!"pdf".equals(formato) && !"xml".equals(formato)) {
            throw new IllegalArgumentException("Formato deve ser pdf ou xml");
        }
        if (Digisan.getApiKey() == null || Digisan.getApiKey().isEmpty()) {
            throw new IllegalStateException("Inicialize Digisan com a API key");
        }
        URL url = new URL(Digisan.fullApiUrl("/nfse/" + id + "/" + formato));
        HttpURLConnection conexao = (HttpURLConnection) url.openConnection();
        conexao.setRequestProperty("x-api-key", Digisan.getApiKey());
        conexao.setRequestProperty("Accept", "pdf".equals(formato) ? "application/pdf" : "application/octet-stream");
        conexao.setConnectTimeout(10000);
        conexao.setReadTimeout(60000);
        try {
            int status = conexao.getResponseCode();
            if (status != 200) {
                String corpo = "";
                InputStream erro = conexao.getErrorStream();
                if (erro != null) {
                    try (InputStream entrada = erro) {
                        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                        byte[] bytes = new byte[4096];
                        int tamanho;
                        while ((tamanho = entrada.read(bytes)) != -1) {
                            buffer.write(bytes, 0, tamanho);
                        }
                        corpo = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                    }
                }
                throw new IOException("Falha no download: HTTP " + status + " " + corpo);
            }
            // Files.copy falha se o destino já existir, evitando sobrescrita silenciosa.
            try (InputStream entrada = conexao.getInputStream()) {
                Files.copy(entrada, destino);
            }
        } finally {
            conexao.disconnect();
        }
    }
}
