# DIGISAN Java

Biblioteca Java para integrar seu sistema às APIs da **DIGISAN**, com modelos para emissão de NFS-e e recursos para consulta, cancelamento e acompanhamento dos documentos.

## Conteúdo

- [Instalação](#instalação)
- [Configuração e autenticação](#configuração-e-autenticação)
- [Emitindo uma NFS-e](#emitindo-uma-nfs-e)
- [Campos da NFS-e](#campos-da-nfs-e)
- [Consultando uma NFS-e](#consultando-uma-nfs-e)
- [Listando NFS-e por período](#listando-nfs-e-por-período)
- [Cancelando uma NFS-e](#cancelando-uma-nfs-e)
- [Obtendo PDF e XML](#obtendo-pdf-e-xml)
- [Recebendo notificações por webhook](#recebendo-notificações-por-webhook)
- [Tratando erros](#tratando-erros)
- [Outras requisições JSON](#outras-requisições-json)
- [Exemplos completos](#exemplos-completos)

## Instalação

Requer **Java 8 a 11**.

Maven:

```xml
<dependency>
    <groupId>br.com.digisan</groupId>
    <artifactId>digisan-java</artifactId>
    <version>1.0.13</version>
</dependency>
```

Gradle:

```groovy
implementation 'br.com.digisan:digisan-java:1.0.13'
```

## Configuração e autenticação

Antes de emitir, tenha uma API key DIGISAN com acesso ao prestador e configure a empresa para emissão, incluindo os dados fiscais e as credenciais exigidas pelo município.

Defina a chave na variável de ambiente `DIGISAN_API_KEY` e inicialize a biblioteca na partida da aplicação:

```java
import br.com.digisan.model.Digisan;

String apiKey = System.getenv("DIGISAN_API_KEY");
if (apiKey == null || apiKey.trim().isEmpty()) {
    throw new IllegalStateException("Defina a variável DIGISAN_API_KEY");
}
Digisan.init(apiKey);
```

As requisições usam `https://api.digisan.com.br/api/v1` e enviam automaticamente a chave no header `x-api-key`. Mantenha a chave fora do código-fonte e dos logs.

A configuração é compartilhada por toda a aplicação Java. Inicialize uma vez; para integrações concorrentes com chaves de empresas diferentes, utilize clientes HTTP com autenticação por requisição.

A emissão de NFS-e exige chave de produção. O parâmetro `live` de `DigisanRequest` não seleciona um ambiente de homologação.

## Emitindo uma NFS-e

Monte o prestador, o tomador e o serviço e chame `enviar()`:

```java
import br.com.digisan.TipoPessoa;
import br.com.digisan.model.Endereco;
import br.com.digisan.model.IndicadorExigibilidade;
import br.com.digisan.model.Municipio;
import br.com.digisan.model.nfse.EnviarNfseResponse;
import br.com.digisan.model.nfse.Nfse;
import br.com.digisan.model.nfse.Prestador;
import br.com.digisan.model.nfse.Servico;
import br.com.digisan.model.nfse.Tomador;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;

// Execute após a inicialização da biblioteca.
Municipio municipio = new Municipio();
municipio.setCodigoIbge("3550308");
municipio.setNome("São Paulo");

Endereco endereco = new Endereco();
endereco.setUf("SP");
endereco.setMunicipio(municipio);
endereco.setLogradouro("Rua de Exemplo");
endereco.setNumero("100");
endereco.setBairro("Centro");
endereco.setCep("01001000");

Tomador tomador = new Tomador();
tomador.setNome("Cliente de Exemplo Ltda.");
tomador.setTipoPessoa(TipoPessoa.JURIDICA);
tomador.setCpfCnpj("11222333000181");
tomador.setEmail("financeiro@example.com");
tomador.setEndereco(endereco);

Servico servico = new Servico();
servico.setDescricao("Serviços de desenvolvimento de software");
servico.setCnae("6201501");
servico.setItemListaServicoLC116("01.01");
servico.setCodigoMunicipio("3550308");
servico.setCodigoMunicipioIncidencia("3550308");
servico.setValorServicos(new BigDecimal("1000.00"));
servico.setAliquotaIss(new BigDecimal("3.00")); // 3%
servico.setValorIss(new BigDecimal("30.00"));
servico.setIssRetido(false);
servico.setIndicadorExigibilidade(IndicadorExigibilidade.EXIGIVEL);

Nfse nota = new Nfse();
nota.setIdExterno("pedido-12345");
nota.setCompetencia(LocalDate.now());
nota.setPrestador(new Prestador("12345678000195"));
nota.setTomador(tomador);
nota.setServico(servico);
nota.setEnviarPorEmail(false);
nota.setMetadados(Collections.singletonMap("pedido", "pedido-12345"));

EnviarNfseResponse resposta = nota.enviar();
String idNota = resposta.getId();
```

Os dados são ilustrativos. Substitua os documentos, endereço, códigos e valores pelos dados da sua operação. O enquadramento e os tributos devem seguir a configuração do prestador e as exigências do município. Use `BigDecimal` construído a partir de texto para valores monetários e alíquotas.

O método pode lançar `DigisanException`; veja [Tratando erros](#tratando-erros).

### Entendendo o retorno

A emissão é **assíncrona**. O `id` retornado identifica a solicitação recebida pela DIGISAN; a autorização será conhecida pela consulta ou por webhook.

Guarde os dois identificadores:

| Identificador | Finalidade |
| --- | --- |
| `idExterno` | Identifica o documento no seu sistema. Use um valor único e estável por operação. |
| `resposta.getId()` | Identifica o documento na DIGISAN. Use nas consultas, no cancelamento e nos downloads. |

O identificador da DIGISAN é obtido na resposta de `enviar()`. Se precisar dele na instância de `Nfse`, atribua-o com `nota.setId(idNota)`.

Se ocorrer uma falha de comunicação após o envio, verifique se a solicitação foi recebida antes de repetir. Evite criar outro `idExterno` para a mesma operação, pois isso pode gerar uma emissão duplicada.

## Campos da NFS-e

### Dados principais

| Campo | Tipo | Descrição |
| --- | --- | --- |
| `idExterno` | `String` | Obrigatório. Identificador único no seu sistema. |
| `prestador` | `Prestador` | Obrigatório. CNPJ da empresa prestadora, previamente configurada para emissão. |
| `servico` | `Servico` | Obrigatório. Descrição, classificação e valores do serviço. |
| `tomador` | `Tomador` | Destinatário do serviço. Obrigatoriedade conforme a operação e o município. |
| `competencia` | `LocalDate` | Data de competência. Se omitida, será utilizada a data atual. |
| `enviarPorEmail` | `Boolean` | Solicita envio do PDF e XML ao tomador. Informe o email do destinatário. Padrão: `false`. |
| `informacoesAdicionais` | `String` | Informações complementares da nota. |
| `metadados` | `Map<String, String>` | Dados de correlação do seu sistema, retornados no webhook. |

### Tomador e endereço

Ao informar um tomador, preencha `nome` e `tipoPessoa`. Use `TipoPessoa.FISICA` para pessoa física e `TipoPessoa.JURIDICA` para pessoa jurídica, com o documento em `cpfCnpj`.

Os campos disponíveis são `nome`, `cpfCnpj`, `codigoEstrangeiro`, `inscricaoEstadual`, `inscricaoMunicipal`, `telefone`, `email`, `tipoPessoa` e `endereco`.

Para endereços nacionais, preencha `uf`, `municipio`, `logradouro`, `numero`, `bairro` e `cep`; `complemento` é opcional. Em `municipio`, informe o código IBGE com `setCodigoIbge(...)`.

Mantenha documentos, CEP e códigos em formato textual, preservando zeros à esquerda. Para operações com tomador estrangeiro, monte os dados por meio de [requisições JSON](#outras-requisições-json), incluindo `tipoPessoa = "ESTRANGEIRO"` e os dados de identificação e endereço exigidos para a operação.

### Serviço

| Campo | Tipo | Descrição |
| --- | --- | --- |
| `descricao` | `String` | Obrigatório. Detalhamento do serviço prestado. |
| `itemListaServicoLC116` | `String` | Obrigatório. Código do serviço conforme o município. |
| `valorServicos` | `BigDecimal` | Obrigatório. Valor total dos serviços, maior que zero. |
| `cnae` | `String` | CNAE relacionado ao serviço. |
| `codigoTributacaoMunicipio` | `String` | Código de tributação municipal. |
| `codigoMunicipio` | `String` | Código IBGE do local da prestação. |
| `codigoMunicipioIncidencia` | `String` | Código IBGE do município de incidência do ISS. |
| `indicadorExigibilidade` | `IndicadorExigibilidade` | Exigibilidade do ISS. Padrão da API: exigível. |
| `issRetido` | `boolean` | Indica retenção do ISS. Padrão: `false`. |
| `aliquotaIss` | `BigDecimal` | Alíquota percentual do ISS: `3.00` representa 3%. |
| `valorIss` | `BigDecimal` | Valor do ISS. |
| `descontoCondicionado` | `BigDecimal` | Valor do desconto condicionado. |
| `descontoIncondicionado` | `BigDecimal` | Valor do desconto incondicionado. |
| `valorCofins`, `valorCsll`, `valorIr`, `valorPis` | `BigDecimal` | Valores dos respectivos tributos. |
| `codigoNbs` | `String` | Código NBS, quando aplicável. |
| `ibscbs` | `IBSCBS` | Dados de IBS/CBS, quando aplicáveis. |

O preenchimento obrigatório pode variar conforme o município e a operação. Informe os valores e códigos fiscais adequados ao seu serviço.

Valores de `IndicadorExigibilidade`:

| Constante | Situação |
| --- | --- |
| `EXIGIVEL` | Exigível. |
| `NAO_INCIDENCIA` | Não incidência. |
| `ISENCAO` | Isenção. |
| `EXPORTACAO` | Exportação. |
| `IMUNIDADE` | Imunidade. |
| `EXIGIBILIDADE_SUSPENSA_POR_DECISAO_JUDICIAL` | Exigibilidade suspensa por decisão judicial. |
| `EXIGIBILIDADE_SUSPENSA_POR_PROCESSO_ADMINISTRATIVO` | Exigibilidade suspensa por processo administrativo. |

### IBS/CBS

Quando o grupo for aplicável à operação, configure-o no serviço:

```java
import br.com.digisan.model.nfse.IBSCBS;

IBSCBS ibscbs = new IBSCBS();
ibscbs.setCst("000");
ibscbs.setCodigoClassificacaoTributaria("000001");
ibscbs.setCodigoIndicadorOperacao("100301");
servico.setIbscbs(ibscbs);
```

Os códigos acima são ilustrativos. Preserve os zeros à esquerda e utilize a classificação da sua operação. Para prestação a ente governamental, informe também `tipoEnteGovernamental` quando exigido: `"1"` para União, `"2"` para Estado, `"3"` para Distrito Federal ou `"4"` para Município.

## Consultando uma NFS-e

Consulte pelo identificador retornado no envio:

```java
import br.com.digisan.model.DigisanRequest;
import com.google.gson.JsonObject;

JsonObject consulta = new DigisanRequest("GET", "/nfse/" + idNota).execute();
String status = consulta.get("status").getAsString();
```

Entre os campos retornados estão `id`, `idExterno`, `status`, `numero`, `serie`, `codigoVerificacao`, `competencia`, `criadaEm`, `dataAutorizacao`, `tomador`, `servico`, `pdf` e `xml`. Campos sem valor podem ser omitidos.

| Status | Significado |
| --- | --- |
| `PENDENTE`, `PROCESSAMENTO`, `AGUARDANDO_RETORNO_ENVIO` | Emissão aguardando conclusão. |
| `AUTORIZADA` | Nota autorizada; PDF e XML disponíveis. |
| `FALHA_EMISSAO` | Emissão com falha. Consulte `mensagemRejeicao`. |
| `PROCESSAMENTO_CANCELAMENTO`, `AGUARDANDO_RETORNO_CANCELAMENTO` | Cancelamento aguardando conclusão. |
| `CANCELADA` | Nota cancelada. |

Leia também o objeto `cancelamento`, quando presente. Um cancelamento rejeitado pode manter a nota com status `AUTORIZADA`.

Para receber o resultado automaticamente, configure um [webhook](#recebendo-notificações-por-webhook). Se optar por consultas periódicas, estabeleça intervalos e um limite de tentativas na sua aplicação.

## Listando NFS-e por período

Informe o CNPJ do prestador, o campo de data e o período desejado:

```java
import br.com.digisan.model.DigisanRequest;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

Map<String, Object> filtros = new HashMap<>();
filtros.put("cnpj", "12345678000195");
filtros.put("dataReferencia", "EMISSAO");
filtros.put("dataInicio", "2026-08-01");
filtros.put("dataFim", "2026-08-31");
filtros.put("limit", 50);

DigisanRequest request = new DigisanRequest("GET", "/nfse");
request.setParameters(filtros);
JsonObject pagina = request.execute();
```

- `dataReferencia`: `EMISSAO`, `AUTORIZACAO` ou `COMPETENCIA`.
- `dataInicio` e `dataFim`: datas inclusivas no formato `yyyy-MM-dd`, com intervalo máximo de 31 dias.
- `limit`: de 1 a 100 documentos por página; padrão de 50.

A resposta contém `itens`, `temMais` e, quando houver outra página, `proximoCursor`. Para continuar, envie somente o cursor recebido:

```java
if (pagina.get("temMais").getAsBoolean()) {
    Map<String, Object> parametros = new HashMap<>();
    parametros.put("cursor", pagina.get("proximoCursor").getAsString());

    DigisanRequest proxima = new DigisanRequest("GET", "/nfse");
    proxima.setParameters(parametros);
    JsonObject proximaPagina = proxima.execute();
}
```

Repita enquanto `temMais` for `true`. Nas chamadas com cursor, omita todos os demais filtros, incluindo `limit`.

## Cancelando uma NFS-e

Informe o identificador da nota na DIGISAN, o código e o motivo do cancelamento:

```java
import br.com.digisan.model.nfse.CodigoCancelamento;
import br.com.digisan.model.nfse.Nfse;

Nfse nota = new Nfse();
nota.solicitarCancelamento(
    idNota,
    CodigoCancelamento.SERVICO_NAO_PRESTADO,
    "Serviço não prestado ao tomador"
);
```

A nota deve estar autorizada. O cancelamento depende das regras e dos prazos do município. O método lança `DigisanException` se a solicitação falhar.

| Código | Constante |
| --- | --- |
| 1 | `ERRO_NA_EMISSAO` |
| 2 | `SERVICO_NAO_PRESTADO` |
| 3 | `ERRO_DE_ASSINATURA` |
| 4 | `DUPLICIDADE_DA_NOTA` |
| 5 | `ERRO_DE_PROCESSAMENTO` |

O cancelamento também é assíncrono. Após a solicitação, acompanhe a consulta ou o webhook até conhecer o resultado.

## Obtendo PDF e XML

Os arquivos ficam disponíveis para notas autorizadas ou canceladas:

| Arquivo | Rota |
| --- | --- |
| PDF | `GET /nfse/{id}/pdf` |
| XML | `GET /nfse/{id}/xml` |

Autentique o download com `x-api-key` e leia o corpo como bytes. Para isso, use o método `baixar` disponível no [exemplo de operações](examples/OperacoesNfse.java):

```java
import java.nio.file.Paths;

OperacoesNfse.baixar(idNota, "pdf", Paths.get("nota.pdf"));
OperacoesNfse.baixar(idNota, "xml", Paths.get("nota.xml"));
```

Esse exemplo configura timeouts, verifica o status HTTP e grava o arquivo no destino informado. O diretório deve existir e o arquivo de destino não pode existir previamente.

Os campos `pdf` e `xml` retornados pela consulta e pelos webhooks contêm URLs autenticadas. Para acessá-las, envie a mesma API key.

## Recebendo notificações por webhook

Configure uma URL da sua aplicação para receber os resultados de emissão e cancelamento. O endpoint deve estar acessível pela DIGISAN e aceitar o método HTTP configurado.

### Cadastrando o endpoint

O exemplo de operações inclui o método `cadastrarWebhook`:

```java
String segredo = System.getenv("DIGISAN_WEBHOOK_SECRET");
if (segredo == null || segredo.trim().isEmpty()) {
    throw new IllegalStateException("Defina a variável DIGISAN_WEBHOOK_SECRET");
}
OperacoesNfse.cadastrarWebhook(
    "https://seu-sistema.example/webhooks/digisan",
    segredo
);
```

Ele envia `POST /webhook`, verifica o retorno HTTP 201 e configura o header `Authorization: Bearer <segredo>` nas notificações. Valide esse header no receptor. Utilize um segredo próprio para o webhook, separado da API key DIGISAN.

Existe um cadastro por empresa vinculada à chave. As operações de configuração são:

| Operação | Método e rota | Corpo |
| --- | --- | --- |
| Cadastrar | `POST /webhook` | `url`, `method` e `headers` opcionais. |
| Consultar | `GET /webhook` | Sem corpo. |
| Atualizar | `PUT /webhook` | `url`, `method` e `headers` opcionais. |
| Ativar ou desativar | `PUT /webhook/status` | `{"ativo":true}` ou `{"ativo":false}`. |

### Processando as notificações

Exemplo parcial de uma autorização:

```json
{
  "documento": "nfse",
  "id": "ID_DA_NOTA_NA_DIGISAN",
  "idExterno": "pedido-12345",
  "emissao": "2026-08-14T15:30:00Z",
  "status": "AUTORIZADA",
  "mensagem": "NFSe autorizada com sucesso",
  "metadados": {
    "pedido": "pedido-12345"
  }
}
```

Conforme o evento, também são enviados prestador, tomador, valor líquido, numeração, código de verificação e URLs dos documentos. Em eventos de cancelamento, o objeto `cancelamento` informa `status` (`CANCELADO` ou `REJEITADO`), `data` e/ou `mensagemRejeicao`.

Para ler o JSON recebido no seu endpoint:

```java
import com.google.gson.Gson;
import com.google.gson.JsonObject;

JsonObject evento = new Gson().fromJson(corpoRecebido, JsonObject.class);
String idNota = evento.get("id").getAsString();
String status = evento.get("status").getAsString();

if (evento.has("cancelamento") && evento.get("cancelamento").isJsonObject()) {
    JsonObject cancelamento = evento.getAsJsonObject("cancelamento");
    String statusCancelamento = cancelamento.get("status").getAsString();
}
```

Persista ou enfileire o evento antes de responder com sucesso. Processe notificações repetidas sem duplicar efeitos no seu sistema. Considere o estado da nota e o do cancelamento: uma mesma nota pode gerar vários eventos.

## Tratando erros

Trate `DigisanException` nas chamadas da biblioteca:

```java
import br.com.digisan.model.DigisanError;
import br.com.digisan.model.DigisanException;
import br.com.digisan.model.nfse.EnviarNfseResponse;

try {
    EnviarNfseResponse resposta = nota.enviar();
    String idNota = resposta.getId();
    // Armazene o identificador junto ao pedido no seu sistema.
} catch (DigisanException erro) {
    System.err.println("HTTP: " + erro.getReturnCode());
    System.err.println(erro.getMessage());

    for (DigisanError detalhe : erro.getErrors()) {
        System.err.println(detalhe.getParameterName() + ": " + detalhe.getMessage());
    }
}
```

`getErrors()` contém os detalhes de validação, quando disponíveis. Em falhas anteriores à resposta HTTP, `getReturnCode()` pode ser `0`.

Uma falha de emissão após o aceite é informada na consulta ou no webhook. Consulte `mensagemRejeicao` para identificar o motivo.

| Situação | Como proceder |
| --- | --- |
| Dados inválidos | Corrija os campos indicados na resposta e confira a configuração fiscal. |
| Falha de autenticação | Verifique a chave e o acesso ao prestador. |
| Documento não encontrado | Confira o identificador e a permissão da chave para acessar o documento. |
| Limite de consultas excedido | Aguarde antes de consultar novamente. |
| Indisponibilidade ou falha de conexão | Aguarde e verifique o resultado de operações já enviadas antes de repetir. |

Para inspecionar diretamente o status HTTP e o corpo JSON de uma operação, utilize `RestClient` e `DigisanResponse`, como no exemplo de cadastro de webhook. Se precisar controlar timeouts ou ler headers de resposta, utilize um cliente HTTP próprio com a autenticação `x-api-key`.

## Outras requisições JSON

Use `DigisanRequest` para chamadas JSON. Informe o método, o caminho iniciado por `/` e, se necessário, os parâmetros. O caminho é relativo a `https://api.digisan.com.br/api/v1`.

- Em `GET`, os parâmetros são enviados na query string.
- Em `POST`, `PUT` e `DELETE`, os parâmetros são enviados no corpo JSON.
- O retorno pode ser lido como `JsonObject`, `JsonArray` ou `JsonElement`, conforme o formato da resposta.

Por exemplo, para consultar os municípios disponíveis:

```java
import br.com.digisan.model.DigisanRequest;
import com.google.gson.JsonArray;

JsonArray cidades = new DigisanRequest("GET", "/nfse/cidades").execute();
```

Inicialize a biblioteca com a API key antes dessas chamadas. Para respostas com status diferente de 200, como o cadastro de webhook com HTTP 201, use `RestClient` para verificar o status esperado.

Para incluir campos adicionais de emissão, como `padraoNacional`, monte o corpo a partir da nota:

```java
import br.com.digisan.model.DigisanRequest;
import br.com.digisan.util.JSONUtils;
import com.google.gson.JsonObject;
import java.util.Map;

Map<String, Object> parametros = JSONUtils.objectToMap(nota);
parametros.put("padraoNacional", true);

DigisanRequest request = new DigisanRequest("POST", "/nfse");
request.setParameters(parametros);
JsonObject resposta = request.execute();
String idNota = resposta.get("id").getAsString();
```

Utilize `padraoNacional` somente quando aplicável. Estruturas adicionais podem ser incluídas como mapas aninhados, seguindo os campos aceitos pela API.

## Exemplos completos

- [EmissaoNfse.java](examples/EmissaoNfse.java): montagem de uma NFS-e. O `main` imprime o JSON sem enviar a nota.
- [OperacoesNfse.java](examples/OperacoesNfse.java): consulta, cancelamento, cadastro de webhook e download dos documentos.

Para compilar e executar a montagem local do exemplo, na raiz deste repositório:

```bash
mvn compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
mkdir -p target/examples
javac -encoding UTF-8 -cp "target/classes:$(cat target/classpath.txt)" -d target/examples examples/*.java
java -cp "target/examples:target/classes:$(cat target/classpath.txt)" EmissaoNfse
```

Os comandos usam o separador de classpath do Linux/macOS. No Windows, utilize `;` no lugar de `:`.
