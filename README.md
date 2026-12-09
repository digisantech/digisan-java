# Digisan Java

Biblioteca Java para integrar seu sistema às APIs da Digisan. Esta versão oferece modelos para **envio de NFS-e** e um cliente HTTP para operações JSON da API.

O envio é assíncrono: receber um `id` confirma o recebimento da solicitação. Consulte a nota ou receba um webhook para saber se ela foi autorizada.

Este guia descreve a versão **1.0.13**, declarada no `pom.xml`, e os contratos encontrados no código da API `diginfe`. A existência da versão no projeto não confirma sua publicação em um repositório de artefatos.

## Índice

- [Instalação e requisitos](#instalação-e-requisitos)
- [Autenticação e ambiente](#autenticação-e-ambiente)
- [Primeira NFS-e](#primeira-nfs-e)
- [Referência dos campos](#referência-dos-campos)
- [Consulta e acompanhamento](#consulta-e-acompanhamento)
- [Cancelamento](#cancelamento)
- [Download de PDF e XML](#download-de-pdf-e-xml)
- [Webhooks](#webhooks)
- [Requisições genéricas](#requisições-genéricas)
- [Tratamento de erros](#tratamento-de-erros)
- [Limitações e resolução de problemas](#limitações-e-resolução-de-problemas)
- [Exemplos executáveis e fontes](#exemplos-executáveis-e-fontes)

## Instalação e requisitos

Use **Java 8 a 11**. O projeto compila para Java 8, mas o cliente HTTP rejeita versões superiores a 11 em tempo de execução. Java 6 e 7 não executam este artefato, apesar da mensagem antiga exibida pelo cliente (`>= 6 and <= 11`).

Maven:

```xml
<dependency>
    <groupId>br.com.digisan</groupId>
    <artifactId>digisan-java</artifactId>
    <version>1.0.13</version>
</dependency>
```

Gradle (Groovy):

```groovy
implementation 'br.com.digisan:digisan-java:1.0.13'
```

Se a versão ainda não estiver disponível no repositório Maven usado pela sua aplicação, instale este checkout no repositório local:

```bash
mvn install -DskipTests
```

As dependências Gson, Jersey, JAX-RS e Bouncy Castle são declaradas transitivamente no `pom.xml`.

## Autenticação e ambiente

Obtenha uma API key Digisan com acesso ao prestador e mantenha a empresa configurada para emissão, incluindo os dados fiscais e as credenciais/certificado exigidos pelo município ou provedor. O modelo `Prestador` envia apenas o CNPJ; ele não cadastra a empresa nem envia um certificado.

Inicialize a biblioteca antes de qualquer chamada:

```java
import br.com.digisan.model.Digisan;

String apiKey = System.getenv("DIGISAN_API_KEY");
if (apiKey == null || apiKey.trim().isEmpty()) {
    throw new IllegalStateException("Defina DIGISAN_API_KEY");
}
Digisan.init(apiKey);
```

O cliente adiciona automaticamente o header `x-api-key`. Guarde a chave fora do código e não a registre em logs.

- URL base fixa: `https://api.digisan.com.br/api/v1`.
- `Digisan.init(...)` altera uma chave **estática, compartilhada por toda a JVM**. Inicialize uma vez para a integração. Não alterne chaves por requisição em aplicações concorrentes com múltiplas contas.
- O argumento `live` de `DigisanRequest` não altera a URL nem seleciona ambiente.
- No código da API consultado, a emissão de NFS-e recusa chaves de homologação (`AMBIENTE_NAO_SUPORTADO`). Não use `live = false` como mecanismo de teste.

## Primeira NFS-e

O exemplo completo com imports está em [examples/EmissaoNfse.java](examples/EmissaoNfse.java). Seu `main` apenas imprime o JSON; nenhuma nota é enviada.

```java
import br.com.digisan.model.nfse.EnviarNfseResponse;
import br.com.digisan.model.nfse.Nfse;

// Após Digisan.init(apiKey), usando a classe de exemplo:
Nfse nota = EmissaoNfse.montar();

// Substitua os dados de exemplo pelos dados reais antes de enviar.
nota.setIdExterno("pedido-12345");
EnviarNfseResponse resposta = nota.enviar();
String idDigisan = resposta.getId();
// Persista idDigisan junto ao seu pedido para consultar a situação depois.
```

O método `enviar()` lança `DigisanException`; trate-a conforme [Tratamento de erros](#tratamento-de-erros) ou declare-a no método chamador.

Antes de enviar, ajuste o CNPJ do prestador, o tomador, o endereço, os códigos de serviço e a tributação. Os dados de exemplo são ilustrativos e não representam uma configuração fiscal homologada.

A montagem do serviço usa os setters da biblioteca:

```java
Servico servico = new Servico();
servico.setDescricao("Serviços de desenvolvimento de software");
servico.setItemListaServicoLC116("01.01");
servico.setCodigoMunicipio("3550308");
servico.setCodigoMunicipioIncidencia("3550308");
servico.setValorServicos(new BigDecimal("1000.00"));
servico.setAliquotaIss(new BigDecimal("3.00")); // percentual: 3%
servico.setValorIss(new BigDecimal("30.00"));
servico.setIssRetido(false);
servico.setIndicadorExigibilidade(IndicadorExigibilidade.EXIGIVEL);
nota.setServico(servico);
```

Use `BigDecimal` construído a partir de texto. Não passe valores monetários por `double`. A biblioteca não calcula os tributos nem valida as regras municipais antes de transmitir.

### Identificadores e reenvio

`idExterno` é o identificador do documento no seu sistema. Use um valor estável por operação e armazene a relação com o `id` retornado pela Digisan. É o `id` da Digisan que vai nas rotas de consulta, cancelamento e download.

Não conte com reenvio incondicionalmente idempotente: no fluxo legado da API, pedidos com o mesmo `idExterno` podem ser reaproveitados quando estão `PENDENTE` ou `FALHA_EMISSAO`; outros estados são recusados como já processados. Se uma chamada perder a resposta, reconcilie a emissão antes de tentar outra vez, sem gerar um novo identificador automaticamente.

`nota.enviar()` retorna somente `EnviarNfseResponse.id`. Ele **não** preenche `nota.getId()`.

## Referência dos campos

As exigências abaixo combinam os modelos da biblioteca com as validações do DTO da API. Município, provedor e cadastro do prestador podem exigir outros dados.

### Nfse

| Campo | Tipo Java | Uso |
| --- | --- | --- |
| `idExterno` | `String` | Obrigatório; identificador no seu sistema. |
| `prestador` | `Prestador` | Obrigatório; crie com `new Prestador(cnpj)`. |
| `servico` | `Servico` | Obrigatório; dados e valores do serviço. |
| `tomador` | `Tomador` | Opcional no DTO da API; exigência depende da operação. |
| `competencia` | `LocalDate` | Serializada como `yyyy-MM-dd`; API usa a data atual se ausente. |
| `enviarPorEmail` | `Boolean` | Solicita envio por email; informe o email do tomador. API usa `false` se ausente. |
| `informacoesAdicionais` | `String` | Texto complementar. |
| `metadados` | `Map<String, String>` | Dados de correlação retornados no webhook. |

### Tomador e endereço

Se informar `tomador`, preencha `nome` e `tipoPessoa`. Para destinatários nacionais, informe `cpfCnpj` como texto; preserve zeros à esquerda. A biblioteca oferece `TipoPessoa.FISICA` e `TipoPessoa.JURIDICA`.

Também estão disponíveis `codigoEstrangeiro`, `inscricaoEstadual`, `inscricaoMunicipal`, `telefone`, `email` e `endereco`. A API aceita `ESTRANGEIRO`, mas o enum da biblioteca não possui esse valor; use um payload via mapa quando necessário.

`Endereco` contém `uf`, `municipio`, `logradouro`, `complemento`, `numero`, `bairro`, `cep` e `pais`. Configure o município com `Municipio.setCodigoIbge(...)` e, se necessário, `setNome(...)`. Códigos e documentos devem ser strings.

**Atenção a `pais`:** os campos de `Pais` não possuem `@Expose`. O serializador da biblioteca os omite, produzindo `{}`. Para enviar um país preenchido, use um mapa explícito no payload conforme [Requisições genéricas](#requisições-genéricas).

### Serviço

| Campos | Tipo Java | Uso |
| --- | --- | --- |
| `descricao` | `String` | Obrigatório, não vazio. |
| `itemListaServicoLC116` | `String` | Obrigatório; formato/código conforme município. |
| `valorServicos` | `BigDecimal` | Obrigatório e maior que zero. |
| `cnae`, `codigoTributacaoMunicipio` | `String` | Classificação conforme prestador e município. |
| `codigoMunicipio` | `String` | Código IBGE do local da prestação. |
| `codigoMunicipioIncidencia` | `String` | Código IBGE do município de incidência do ISS. |
| `indicadorExigibilidade` | `IndicadorExigibilidade` | Situação do ISS; API usa `1` se ausente. |
| `issRetido` | `boolean` | Indica retenção; padrão Java `false`. |
| `aliquotaIss`, `valorIss` | `BigDecimal` | Percentual e valor do ISS. |
| `descontoCondicionado`, `descontoIncondicionado` | `BigDecimal` | Valores dos descontos. |
| `valorCofins`, `valorCsll`, `valorIr`, `valorPis` | `BigDecimal` | Valores dos respectivos tributos. |
| `codigoNbs` | `String` | Código NBS, quando aplicável. |
| `ibscbs` | `IBSCBS` | Grupo IBS/CBS, quando aplicável. |

O enum `IndicadorExigibilidade` é serializado com os códigos:

| Constante | Código |
| --- | --- |
| `EXIGIVEL` | `1` |
| `NAO_INCIDENCIA` | `2` |
| `ISENCAO` | `3` |
| `EXPORTACAO` | `4` |
| `IMUNIDADE` | `5` |
| `EXIGIBILIDADE_SUSPENSA_POR_DECISAO_JUDICIAL` | `6` |
| `EXIGIBILIDADE_SUSPENSA_POR_PROCESSO_ADMINISTRATIVO` | `7` |

### NBS e IBS/CBS

Os campos abaixo estão disponíveis no código da versão 1.0.13:

```java
IBSCBS ibscbs = new IBSCBS();
ibscbs.setCst("000");
ibscbs.setCodigoClassificacaoTributaria("000001");
ibscbs.setCodigoIndicadorOperacao("100301");
servico.setIbscbs(ibscbs);
// Quando aplicável: ibscbs.setTipoEnteGovernamental(...);
// Quando aplicável: servico.setCodigoNbs(...);
```

Os códigos são ilustrativos; use os adequados à operação e preserve zeros à esquerda. Consulte as exigências vigentes do provedor para o preenchimento fiscal.

A API possui campos adicionais ausentes dos modelos da lib, como `padraoNacional`, `naturezaTributacao`, `emissao`, deduções, retenções específicas, `ibscbs.tipoOperacao` e `ibscbs.imovel`. Para esses casos, complemente um mapa. A existência de `Deducao` e `TipoDeducao` na biblioteca não inclui deduções no envio: `Servico` não tem esse atributo.

## Consulta e acompanhamento

A biblioteca não possui `Nfse.consultar()`. Use `DigisanRequest` e receba o JSON da API:

```java
import br.com.digisan.model.DigisanRequest;
import com.google.gson.JsonObject;

JsonObject consulta = new DigisanRequest("GET", "/nfse/" + idDigisan).execute();
String status = consulta.get("status").getAsString();
```

A resposta pode conter `documento`, `id`, `idExterno`, `status`, `competencia`, `criadaEm`, `dataAutorizacao`, `tomador`, `servico`, `numero`, `serie`, `lote`, `codigoVerificacao`, `mensagemRejeicao`, `cancelamento`, `pdf` e `xml`. Campos sem valor podem ser omitidos.

| Situação | Ação do integrador |
| --- | --- |
| `PENDENTE`, `PROCESSAMENTO`, `AGUARDANDO_RETORNO_ENVIO` | Aguarde processamento e consulte depois. |
| `AUTORIZADA` | Emissão concluída; documentos disponíveis. |
| `FALHA_EMISSAO` | Leia `mensagemRejeicao` e corrija a causa antes de reenviar. |
| `PROCESSAMENTO_CANCELAMENTO`, `AGUARDANDO_RETORNO_CANCELAMENTO` | Aguarde o resultado do cancelamento. |
| `CANCELADA` | Cancelamento concluído. |

Esses são estados relevantes ao acompanhamento, não uma lista fechada de todos os estados fiscais. Leia também o objeto `cancelamento`: uma rejeição de cancelamento pode manter a nota como `AUTORIZADA`.

Prefira webhooks para notificações. Se usar consultas periódicas, aumente o intervalo entre tentativas e limite a duração do acompanhamento. A biblioteca não implementa polling ou retentativas.

### Listagem por período

A API oferece `GET /nfse` com paginação por cursor:

```java
Map<String, Object> filtros = new HashMap<>();
filtros.put("cnpj", "12345678000195");
filtros.put("dataReferencia", "EMISSAO"); // ou AUTORIZACAO / COMPETENCIA
filtros.put("dataInicio", "2026-08-01");
filtros.put("dataFim", "2026-08-31");
filtros.put("limit", 50);

DigisanRequest request = new DigisanRequest("GET", "/nfse");
request.setParameters(filtros);
JsonObject pagina = request.execute();
// Leia itens, temMais e proximoCursor.
```

O período é inclusivo e limitado a 31 dias; `limit` vai de 1 a 100 (padrão 50). Para a próxima página, envie **somente** `cursor`, com o valor de `proximoCursor`, sem repetir filtros nem `limit`.

## Cancelamento

**Use a rota atual da API:** `POST /nfse/{id}/cancelar`. Nesta versão, `Nfse.solicitarCancelamento(...)` chama `/nfse/cancelar/{id}`, que diverge do contrato da API consultada.

```java
import br.com.digisan.model.nfse.CodigoCancelamento;

DigisanRequest request = new DigisanRequest("POST", "/nfse/" + idDigisan + "/cancelar");
Map<String, Object> parametros = new HashMap<>();
parametros.put("codigo", CodigoCancelamento.SERVICO_NAO_PRESTADO.getCodigo());
parametros.put("motivo", "Serviço não prestado ao tomador");
request.setParameters(parametros);
JsonObject resposta = request.execute();
```

A nota deve estar autorizada e o cancelamento depende das regras e do suporte do município/provedor. A resposta HTTP 200 com `{"mensagem":"Cancelamento em processamento"}` confirma apenas a solicitação. Acompanhe o resultado pela consulta ou webhook.

| Constante `CodigoCancelamento` | Código |
| --- | --- |
| `ERRO_NA_EMISSAO` | 1 |
| `SERVICO_NAO_PRESTADO` | 2 |
| `ERRO_DE_ASSINATURA` | 3 |
| `DUPLICIDADE_DA_NOTA` | 4 |
| `ERRO_DE_PROCESSAMENTO` | 5 |

## Download de PDF e XML

Após autorização ou cancelamento, use `GET /nfse/{id}/pdf` e `GET /nfse/{id}/xml`, autenticando com `x-api-key`.

Essas rotas retornam arquivos. `DigisanRequest` e `RestClient` tentam interpretar toda resposta como JSON, portanto utilize um cliente que leia bytes. O método `baixar` em [examples/OperacoesNfse.java](examples/OperacoesNfse.java) implementa o download com `HttpURLConnection`, timeouts e verificação de HTTP:

```java
OperacoesNfse.baixar(idDigisan, "pdf", java.nio.file.Paths.get("nota.pdf"));
OperacoesNfse.baixar(idDigisan, "xml", java.nio.file.Paths.get("nota.xml"));
```

As URLs retornadas em consultas e webhooks também apontam para essas rotas autenticadas. O exemplo não sobrescreve um arquivo existente.

## Webhooks

O receptor HTTP é uma rota da sua aplicação, que precisa ser acessível pela Digisan. A biblioteca não sobe um servidor para recebê-los.

### Cadastro

Envie `POST /webhook` com o corpo:

```json
{
  "url": "https://seu-sistema.example/webhooks/digisan",
  "method": "POST",
  "headers": {
    "Authorization": "Bearer SEGREDO_DO_SEU_RECEPTOR"
  }
}
```

Valide esse segredo no receptor. Ele é um segredo escolhido para seu endpoint, separado da API key Digisan.

O cadastro retorna **HTTP 201**. `DigisanRequest.execute()` só considera HTTP 200 como sucesso e pode lançar erro mesmo após o cadastro ter sido salvo. Use `RestClient` verificando `DigisanResponse.getCode()`, como no método `cadastrarWebhook` de [examples/OperacoesNfse.java](examples/OperacoesNfse.java).

Existe um cadastro por empresa vinculada à chave. Para ler a configuração, use `GET /webhook`; para atualizar, `PUT /webhook` com o mesmo formato de corpo; para ativar/desativar, `PUT /webhook/status` com `{"ativo":true}` ou `{"ativo":false}`. Essas operações retornam HTTP 200 e podem usar `DigisanRequest`.

### Recebimento

Exemplo parcial de evento de autorização:

```json
{
  "documento": "nfse",
  "id": "ID_DA_NOTA_NA_DIGISAN",
  "idExterno": "pedido-12345",
  "emissao": "2026-08-14T15:30:00Z",
  "status": "AUTORIZADA",
  "mensagem": "NFSe autorizada com sucesso",
  "metadados": { "pedido": "pedido-12345" }
}
```

Também podem vir prestador, tomador, valor líquido, numeração, código de verificação, links de PDF/XML e identificadores nacionais. O objeto `cancelamento`, quando presente, contém `status` (`CANCELADO` ou `REJEITADO`), `data` e/ou `mensagemRejeicao`.

**Não desserialize o evento atual diretamente em `ConteudoWebhook` usando `JSONUtils`:** esse modelo não tem `@Expose`, seu campo `cancelamento` é `LocalDateTime` em vez de objeto e não há adaptador de `LocalDateTime`. Leia como `JsonObject` ou crie um DTO compatível com o payload atual usando seu próprio serializador:

```java
JsonObject evento = new com.google.gson.Gson().fromJson(corpoRecebido, JsonObject.class);
String id = evento.get("id").getAsString();
String status = evento.get("status").getAsString();
if (evento.has("cancelamento") && evento.get("cancelamento").isJsonObject()) {
    JsonObject cancelamento = evento.getAsJsonObject("cancelamento");
    // Leia status e mensagemRejeicao do cancelamento separadamente.
}
```

Persista ou enfileire o evento antes de responder com sucesso. Processe repetições sem duplicar efeitos e considere tanto o estado da nota quanto o do cancelamento; uma mesma nota pode gerar vários eventos ao longo do tempo.

## Requisições genéricas

`DigisanRequest` recebe método, caminho relativo à URL base e um `Map<String, Object>`. Em GET, o mapa vira query string; em POST/PUT/DELETE, vira corpo JSON. O retorno efetivo é um `JsonElement` do Gson, apesar da assinatura genérica `<T> T`.

```java
com.google.gson.JsonElement resultado = new DigisanRequest("GET", "/nfse/cidades").execute();
com.google.gson.JsonArray cidades = resultado.getAsJsonArray();
```

Sempre inclua `/` no início do caminho. Não repita `/api/v1` e não passe uma URL completa. A biblioteca exige inicialização com API key até para cidades, embora essas rotas sejam públicas na API.

Para enviar campos que os modelos ainda não expõem:

```java
Map<String, Object> payload = JSONUtils.objectToMap(nota);
payload.put("padraoNacional", true); // somente se aplicável à emissão
DigisanRequest request = new DigisanRequest("POST", "/nfse");
request.setParameters(payload);
JsonObject resposta = request.execute();
```

Para estruturas adicionais, inclua mapas aninhados com os nomes do contrato da API. Não adicione campos a objetos Java sem verificar a serialização: `JSONUtils` só inclui campos anotados com `@Expose`. `LocalDate` tem suporte à serialização ISO; datas em mapas explícitos podem ser enviadas como strings no formato esperado pela API.

## Tratamento de erros

Chamadas de envio, consulta e cancelamento podem lançar `DigisanException`:

```java
try {
    EnviarNfseResponse resposta = nota.enviar();
    // Persista resposta.getId().
} catch (br.com.digisan.model.DigisanException erro) {
    System.err.println("HTTP: " + erro.getReturnCode());
    System.err.println(erro.getMessage());
    for (br.com.digisan.model.DigisanError detalhe : erro.getErrors()) {
        System.err.println(detalhe.getParameterName() + ": " + detalhe.getMessage());
    }
}
```

`getReturnCode()` pode ser `0` quando o erro ocorre antes de uma resposta HTTP. `getErrors()` pode estar vazio; `getUrl()` e `getMethod()` nem sempre são preenchidos. Uma falha de emissão posterior ao aceite aparece no estado da nota/webhook, não como exceção na chamada original.

O parser da biblioteca entende os formatos antigos com `message` ou `mensagens[].message`. Algumas rotas da API retornam o formato `{"codigo":"...","mensagem":"..."}`, que esse parser não trata e que pode causar `NullPointerException`. Para operações que precisam preservar esse erro, use `RestClient`, verifique `getCode()` e leia `getBody()` antes de convertê-lo. O exemplo de cadastro de webhook mostra essa abordagem.

| Resultado | Encaminhamento |
| --- | --- |
| 400 / validação | Revise os campos, a configuração fiscal e a mensagem retornada. |
| 401 / autenticação | Confira a chave e seu estado. |
| 404 / consulta | Confira o ID e o escopo de acesso da chave ao documento/prestador. |
| 429 / listagem | Aguarde para consultar novamente; a API pode indicar `Retry-After`. |
| 503 / listagem | Trate como indisponibilidade temporária. |
| Erro de conexão ou resposta inválida | Verifique conectividade e reconcilie operações de escrita antes de repetir. |

O cliente não expõe headers de resposta, incluindo `Retry-After`, e não define timeouts de conexão/leitura. Se esses controles forem necessários, utilize um cliente HTTP próprio com a mesma autenticação e o contrato da API.

## Limitações e resolução de problemas

| Sintoma | Causa / solução nesta versão |
| --- | --- |
| `Você precisa informar a API key.` | Execute `Digisan.init(...)` antes da chamada. |
| Erro de versão Java | Use Java 8 a 11; Java 17/21 é bloqueado pelo cliente atual. |
| Cancelamento falha pela rota | Use `POST /nfse/{id}/cancelar` via `DigisanRequest`. |
| Cadastro de webhook salvo, mas chamada falhou | HTTP 201 é rejeitado por `DigisanRequest`; use `RestClient` e consulte o cadastro antes de repetir. |
| Erro ao baixar PDF/XML | Leia bytes com outro cliente; a biblioteca espera JSON. |
| País vazio ou webhook sem dados | Observe as limitações de `@Expose` e do modelo `ConteudoWebhook`. |
| Campo necessário não existe no modelo | Monte um mapa conforme o DTO da API. |
| Envio retornou ID, mas não há nota autorizada | Consulte o processamento e a mensagem de rejeição. |

A biblioteca também define `https.protocols=TLSv1.2` globalmente ao criar o cliente. Não oferece configuração pública de URL base, timeout, retentativas ou chave por instância. Outros documentos fiscais da API não possuem modelos tipados neste projeto.

## Exemplos executáveis e fontes

Os exemplos usam apenas Java 8 e as dependências da biblioteca. Para compilar e visualizar o payload **sem chamar a API**, a partir da raiz do projeto:

```bash
mvn compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
mkdir -p target/examples
javac -encoding UTF-8 -cp "target/classes:$(cat target/classpath.txt)" -d target/examples examples/*.java
java -cp "target/examples:target/classes:$(cat target/classpath.txt)" EmissaoNfse
```

Os comandos acima usam o separador de classpath de Linux/macOS. No Windows, adapte-o para `;`.

- [EmissaoNfse.java](examples/EmissaoNfse.java): montagem de nota e impressão do JSON, sem acesso à rede.
- [OperacoesNfse.java](examples/OperacoesNfse.java): métodos de consulta, cancelamento, cadastro de webhook e download; executam operações reais quando chamados após inicialização.
- [pom.xml](pom.xml): versão, compilação e dependências.
- [Nfse.java](src/main/java/br/com/digisan/model/nfse/Nfse.java), [DigisanRequest.java](src/main/java/br/com/digisan/model/DigisanRequest.java) e [RestClient.java](src/main/java/br/com/digisan/model/RestClient.java): comportamento do SDK.
- [JSONUtils.java](src/main/java/br/com/digisan/util/JSONUtils.java): regras de serialização.

Para atualizar este guia, confira no repositório da API `diginfe` os arquivos sob `src/main/java/br/com/digisan/diginfe/`: `api/v2/api/NFSeAPI.java`, `api/v2/controller/NFSeV2Controller.java`, `api/v2/controller/WebhookController.java`, os DTOs de NFS-e/webhook e `api/v2/service/nfse/EnfileiraNFSe.java`. O pacote interno `api.v2` continua expondo as rotas públicas em `/api/v1`.
