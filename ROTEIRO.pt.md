# Roteiro de estudo — Payment SDET Resilience Lab

Este roteiro é para quem já testa com Appium e Selenium e quer entender **este** repositório: API de pagamentos, REST Assured, WireMock, contrato JSON e resiliência.

Leia junto com o [README.pt.md](README.pt.md). O README explica os conceitos. Aqui a ordem é prática: o que abrir no IntelliJ, o que rodar e o que observar.

Tempo sugerido: **4 a 6 horas**, em sessões curtas. Não precisa terminar tudo no mesmo dia.

---

## O que significa smoke

**Smoke test** (teste de fumaça) é o conjunto **mínimo e rápido** que responde uma pergunta só: **o sistema está de pé e o caminho principal funciona?**

O nome vem da eletrônica: depois de montar um aparelho, liga-se na tomada. Se sair fumaça, nem vale a pena testar o resto. Em software a ideia é a mesma. Antes de gastar tempo com regressão completa, contrato, concorrência ou cashback, você confere se a aplicação sobe e se o fluxo essencial responde.

Em Appium ou Selenium, o smoke costuma ser algo como: abrir o app, fazer login e chegar na home. Se isso falha, o build está quebrado; não adianta rodar a suite de 40 minutos.

Neste laboratório o smoke faz o equivalente na API:

1. A aplicação Spring sobe (`PaymentApplicationSmokeTest`).
2. O ciclo principal responde: autorizar → consultar → estornar (`PaymentLifecycleSmokeTest`).
3. Depois de um aquecimento, essas chamadas cabem em **500 ms** (`SmokePerformanceTest` + `SmokeSlaExtension`).

No código, smoke é a tag JUnit `@Tag("smoke")`. O comando abaixo roda **só** esses testes:

```powershell
.\gradlew.bat test -PincludeTags=smoke
```

| Tipo de teste | Pergunta que ele responde                                 | Neste repositório |
| ------------- | --------------------------------------------------------- | ----------------- |
| **Smoke**     | A API está no ar e o fluxo principal funciona, rápido?    | tag `smoke`       |
| **Regressão** | As regras, os erros e os casos de borda continuam certos? | tag `regression`  |
| **Contrato**  | O JSON ainda tem o formato que o cliente espera?          | tag `contract`    |

Smoke **não** substitui a regressão. Ele é a porta de entrada: se o smoke falha, o restante da suite provavelmente também vai falhar, ou o ambiente nem está utilizável. Se o smoke passa, ainda falta provar `409`, `503`, 12 threads, Golden Master e as regras de cashback.

---

## O que são casos de borda

**Caso de borda** (em inglês, *edge case* ou *boundary case*) é um cenário no **limite** da regra: o valor mínimo, o máximo, o vazio, a segunda tentativa, o instante em que a condição vira. O caminho feliz usa dados confortáveis (`amount: 19.90`, cartão válido, primeira autorização). A borda usa o ponto em que o sistema **muda de comportamento**.

Em Appium ou Selenium, bordas comuns são: campo obrigatório em branco, senha com 1 caractere a menos que o mínimo, lista vazia, último item da página, toque duplo no botão Pagar, sessão expirada no meio do checkout. A tela até pode “parecer ok” no fluxo feliz e quebrar só nesses cantos.

Na API deste laboratório a borda aparece como **código HTTP e regra de negócio**, não como mensagem na tela:

| Borda                                      | Por que é limite                                        | O que a API deve fazer                                | Onde estudar                                           |
| ------------------------------------------ | ------------------------------------------------------- | ----------------------------------------------------- | ------------------------------------------------------ |
| `amount: 0` (ou negativo)                  | A validação exige valor **maior que** zero              | `400`                                                 | `PaymentApiClientTest`, `AuthorizeRequest`             |
| Moeda `"US"` em vez de `"USD"`             | O contrato pede exatamente 3 letras                     | `400`                                                 | `AuthorizeRequest`, `FraudOutageTriageIntegrationTest` |
| `cardToken` ou `idempotencyKey` vazios     | Campo obrigatório em branco                             | `400`                                                 | `FraudOutageTriageIntegrationTest`                     |
| `transactionId` que nunca existiu          | Consulta fora do conjunto conhecido                     | `404`                                                 | `PaymentApiClientTest`                                 |
| Segunda autorização com a **mesma** chave  | Primeira passou; a repetição é o limite da idempotência | `409`, sem segundo pagamento                          | `PaymentApiClientTest`                                 |
| Segundo estorno do mesmo pagamento         | O primeiro estorno já consumiu a regra                  | `422`                                                 | `PaymentLifecycleSmokeTest`, `PaymentApiClientTest`    |
| 12 threads com a mesma chave               | A borda deixa de ser sequencial e vira corrida          | exatamente 1× `201` e 11× `409`                       | `IdempotentAuthorizationConcurrencyTest`               |
| Antifraude com atraso de 2,5 s ou HTTP 500 | A dependência saiu do tempo/contrato saudável           | `503`, nada gravado; a mesma chave **não** vira `409` | `FraudOutageTriageIntegrationTest`                     |
| Cashback de `2000.00` no sábado            | 5% passaria de 50; o teto é o limite                    | cashback travado em `50.00`                           | `CashbackRoiTest`                                      |
| Campanha desligada                         | A regra existe, mas a flag está no extremo “off”        | `503`                                                 | `CashbackRoiTest`                                      |
| Smoke com 500 ms vs 501 ms                 | O orçamento de latência é inclusivo no teto             | 500 ms passa; 501 ms falha                            | `SmokeSlaExtensionTest`                                |

Caminho feliz e caso de borda se complementam:

- o **smoke** pergunta se o meio do caminho funciona;
- a **regressão** pergunta se as bordas continuam protegidas;
- o **contrato** pergunta se o JSON da resposta feliz ainda tem o formato combinado.

Um pagamento de `19.90` que autoriza com `201` não prova que `0` é recusado, nem que a segunda cobrança com a mesma chave é bloqueada. Em pagamento, a borda é exatamente onde mora o prejuízo: cobrança duplicada, estorno duplo, valor inválido aceito.

Ao estudar as sessões, pergunte sempre: **este teste está no meio da regra ou no limite dela?**

---

## Antes de começar

1. Instale o **JDK 21**.
2. Abra a pasta do projeto no IntelliJ IDEA (`File > Open` e escolha a raiz, onde está o `build.gradle.kts`).
3. Espere o Gradle sincronizar. Se pedir o JDK do projeto, aponte para o 21.
4. No terminal do IntelliJ, na raiz do repositório:

```powershell
.\gradlew.bat test -PincludeTags=smoke
```

Esse comando roda só a suite de fumaça (veja [O que significa smoke](#o-que-significa-smoke)). Se o smoke passar, o ambiente está pronto. Abra o relatório:

`build/reports/tests/test/index.html`

Você **não** precisa de Appium Server, ChromeDriver, emulador nem Postman para estudar os testes. A suite sobe a API sozinha.

Opcional: `.\gradlew.bat bootRun` sobe a API em `http://localhost:8080` se quiser chamar um endpoint na mão. Os testes não dependem disso.

---

## Como estudar cada sessão

Para cada bloco abaixo:

1. Abra os arquivos na ordem listada.
2. Rode **só aquela classe** (clique direito na classe > `Run`).
3. Olhe o que o roteiro pede: status HTTP, JSON, stub do WireMock, linha de log.
4. Responda a pergunta do final **antes** de ir para o próximo bloco.

Atalho útil no IntelliJ: `Ctrl+N` (classe) e `Ctrl+Shift+N` (arquivo).

---

## Sessão 0 — O produto, ainda sem framework de teste

**Objetivo:** entender o que a API promete. Sem isso, o teste vira só “chamou e veio 200”.

Abra, nesta ordem:

| Arquivo                                                            | O que olhar                                                                                |
| ------------------------------------------------------------------ | ------------------------------------------------------------------------------------------ |
| `src/main/java/com/lab/payments/web/AuthorizeRequest.java`         | Campos obrigatórios: valor > 0, moeda com 3 letras, `cardToken`, `idempotencyKey`          |
| `src/main/java/com/lab/payments/web/PaymentController.java`        | Três rotas: autorizar, consultar, estornar                                                 |
| `src/main/java/com/lab/payments/service/PaymentService.java`       | A regra: chave repetida falha; fraude é consultada **antes** de gravar; estorno só uma vez |
| `src/main/java/com/lab/payments/web/GlobalExceptionHandler.java`   | Cada erro de negócio vira um código HTTP (`400`, `404`, `409`, `422`, `503`)               |
| `src/main/java/com/lab/payments/gateway/HttpFraudCheckClient.java` | A API **sai** para outro serviço. Timeout curto. Falha vira “fraude indisponível”          |
| `src/main/resources/application.yml`                               | URL do antifraude, timeouts, taxas de cashback                                             |

**Analogia de UI:** isto é o app sob teste. O controller é a tela; o service é a regra por trás do botão; o client de fraude é uma dependência externa, como um backend de QA que às vezes cai.

**Pergunta:** se o antifraude demorar 2,5 segundos, o pagamento deve ser gravado? (A resposta está no timeout de leitura de 1 s e no `503`.)

---

## Sessão 1 — O primeiro teste, o mais parecido com um smoke de UI

**Objetivo:** ver o ciclo completo sem se perder no framework. Este é o smoke funcional: o caminho mínimo que prova que a API de pagamentos está utilizável.

Abra:

1. `src/test/java/com/lab/payments/support/BaseIntegrationTest.java`
2. `src/test/java/com/lab/payments/client/PaymentApiClient.java`
3. `src/test/java/com/lab/payments/support/PaymentRequestBuilder.java`
4. `src/test/java/com/lab/payments/support/PaymentLifecycleSmokeTest.java`

Rode: `PaymentLifecycleSmokeTest`

**O que observar no código:**

- `@SpringBootTest(... RANDOM_PORT)` sobe a API numa porta livre. É o “abrir o app”.
- `WIRE_MOCK` finge o antifraude. Por padrão, qualquer cartão é aprovado.
- `PaymentRequestBuilder.aPayment().build()` gera chave e cartão **novos**.
- O teste não escreve URL nem JSON cru: chama `payments().authorize(...)`.
- O fluxo é: `201` → pegar `transactionId` → `GET 200` → estorno `200` → segundo estorno `422` → id inexistente `404`.
- `@Tag("smoke")` marca o teste para a suite de fumaça: curto, caminho principal, porta de entrada antes da regressão.
- `@Execution(SAME_THREAD)` impede este smoke de misturar métodos em paralelo, porque o SLA de latência trata o primeiro teste da classe como aquecimento.

**O que observar na execução:** o teste passa em poucos segundos, sem browser. No relatório HTML, a classe aparece como smoke.

**Pergunta:** por que o builder gera `idempotencyKey` nova a cada `build()`? (Pista: a suite roda em paralelo.)

---

## Sessão 2 — Page Object da API e os erros que a tela esconde

**Objetivo:** tratar o cliente HTTP como você trata um Page Object. Vários testes desta sessão são **casos de borda**: valor zero, id inexistente, chave repetida, segundo estorno. Veja [O que são casos de borda](#o-que-são-casos-de-borda).

Abra:

1. `src/test/java/com/lab/payments/client/PaymentApiClient.java`
2. `src/test/java/com/lab/payments/client/PromotionApiClient.java`
3. `src/test/java/com/lab/payments/client/PaymentApiClientTest.java`

Rode: `PaymentApiClientTest`

**O que observar:**

| Teste                                               | O que prova                            | Código esperado                             |
| --------------------------------------------------- | -------------------------------------- | ------------------------------------------- |
| `authorizeGetAndRefundStayBehindTheClient`          | Fluxo feliz + segundo estorno recusado | `201`, `200`, `200`, `422`                  |
| `repeatedIdempotencyKeyConflicts`                   | Mesma chave duas vezes                 | primeiro `201`, segundo `409`               |
| `unknownPaymentIsNotFound`                          | Id inventado                           | `404`                                       |
| `nonPositiveAmountIsRejected`                       | Valor zero (borda da validação)        | `400`                                       |
| `cashbackQuoteIsRequestedThroughThePromotionClient` | Outro client, outra rota               | `200` e regra `STANDARD` ou `WEEKEND_BOOST` |

Repare: o teste de cashback **aceita as duas regras**. Ele só prova que o endpoint responde. A conta exata (2% vs 5%) fica para a sessão 7, com relógio fixo. Se o CI rodar no sábado, este teste ainda passa.

**Pergunta:** se a rota mudar de `/api/v1` para `/api/v2`, quantos arquivos de **teste de cenário** você precisaria editar, se todos passarem pelo client?

---

## Sessão 3 — Dados isolados (o “usuário único” do paralelo)

**Objetivo:** entender por que teste paralelo de API quebra do mesmo jeito que dois testes de UI no mesmo login.

Abra:

1. `src/test/java/com/lab/payments/support/PaymentRequestBuilder.java`
2. `src/test/java/com/lab/payments/support/PaymentRequestBuilderTest.java`
3. `src/test/resources/junit-platform.properties`
4. `build.gradle.kts` (bloco `tasks.test`)

Rode: `PaymentRequestBuilderTest`

**O que observar:**

- Cada builder nasce com UUID diferente em `cardToken` e `idempotencyKey`.
- Quem precisa da **mesma** chave (o teste de concorrência) chama `.idempotencyKey("...")` de propósito.
- JUnit está com paralelo ligado para classes **e** métodos.

**Experimento (opcional):** em um teste qualquer, fixe a mesma `idempotencyKey` em duas chamadas de classes diferentes e rode a suite. Um dos testes pode tomar `409` sem ter culpa. Depois desfaça.

**Pergunta:** em Appium, qual é o equivalente a reutilizar a mesma `idempotencyKey` em dois testes paralelos?

---

## Sessão 4 — Quando a dependência cai (WireMock no lugar do backend)

**Objetivo:** simular falha de rede, coisa que em UI costuma aparecer como spinner eterno ou mensagem genérica.

Abra:

1. `src/main/java/com/lab/payments/gateway/HttpFraudCheckClient.java`
2. Os métodos `stubApproved`, `stubFraudStatus` e `stubFraudDelay` em `BaseIntegrationTest.java`
3. `src/test/java/com/lab/payments/triage/FraudOutageTriageIntegrationTest.java`

Rode: `FraudOutageTriageIntegrationTest`

**O que observar:**

- `stubFraudDelay(..., 2_500)` faz o antifraude **atrasar 2,5 s**. O client da API desiste em 1 s.
- `stubFraudStatus(..., 500)` faz o antifraude devolver erro de servidor.
- Nos dois casos a API de pagamentos responde **`503`**, com o texto `Fraud check unavailable`.
- A segunda autorização com a **mesma** chave também dá `503`, e **não** `409`. Nada foi gravado, então a chave continua livre.
- `verifyFraudCalls(cardToken, 2)` confere que o WireMock recebeu duas chamadas. É o equivalente a verificar que o app realmente tentou o backend.
- `@ResourceLock("wiremock")` e `@Timeout(20)` existem porque o stub é compartilhado e o atraso não pode travar a suite.
- O payload inválido (`amount` zero, moeda `"US"`) espera `400`. Isso é dado de teste ruim, não queda de ambiente.

**Pergunta:** por que `409` na segunda chamada seria um bug neste cenário de queda?

---

## Sessão 5 — Doze threads, uma chave só

**Objetivo:** ver um bug que o fluxo sequencial (“cliquei, esperei, cliquei de novo”) pode não pegar.

Abra:

1. `src/main/java/com/lab/payments/repository/InMemoryPaymentRepository.java` — em especial `saveIfIdempotencyKeyAbsent` e `putIfAbsent`
2. `src/test/java/com/lab/payments/support/IdempotentAuthorizationConcurrencyTest.java`

Rode: `IdempotentAuthorizationConcurrencyTest` algumas vezes. O resultado precisa ser estável.

**O que observar:**

- 12 threads esperam no `CountDownLatch` e largam **juntas**.
- Todas enviam o **mesmo** `PaymentRequest`.
- Esperado: **1** resposta `201` e **11** respostas `409`.
- Um único `transactionId` consegue ser consultado com `200`.

**Analogia de UI:** dois aparelhos tocando “Pagar” no mesmo instante. A API precisa escolher um vencedor.

**Pergunta:** se o repositório fizesse “consulta se existe; se não existe, grava” **sem** operação atômica, o que as 12 threads poderiam criar?

---

## Sessão 6 — Contrato do JSON (o “screenshot” da API)

**Objetivo:** separar “o fluxo funcionou” de “o formato que o app consome continua o mesmo”.

Abra:

1. `src/test/resources/approval/payment-authorized.json`
2. `src/test/resources/approval/payment-refunded.json`
3. `src/main/java/com/lab/payments/web/PaymentResponse.java`
4. `src/test/java/com/lab/payments/approval/PaymentContractApprovalTest.java`

Rode: `PaymentContractApprovalTest`

**O que observar:**

- O gabarito **não** tem `transactionId` nem timestamps. Esses campos mudam a cada execução.
- O teste compara o JSON real com o arquivo e **ignora** `transactionId`, `createdAt`, `refundedAt`.
- O que fica travado: `amount`, `currency`, `status`.
- A tag é `contract`, não `smoke`. Contrato e fumaça respondem perguntas diferentes.

**Experimento (opcional):** no gabarito, troque `AUTHORIZED` por `APPROVED`, rode o teste, leia a falha do JsonUnit e **desfaça**. Veja se o relatório mostra `FAILURE_TRIAGE` com `CONTRACT_SCHEMA_MISMATCH`.

**Pergunta:** por que comparar o JSON inteiro, incluindo o UUID, deixaria este teste flaky?

---

## Sessão 7 — Cashback sem esperar o fim de semana

**Objetivo:** testar regra volátil no processo, sem calendário real e sem subir a API inteira.

Abra:

1. `src/main/java/com/lab/payments/promotions/CashbackService.java`
2. `src/main/java/com/lab/payments/promotions/CashbackProperties.java`
3. `src/test/java/com/lab/payments/roi/CashbackRoiTest.java`

Rode: `CashbackRoiTest`

**O que observar:**

| Teste                                         | Relógio / flag          | Resultado                          |
| --------------------------------------------- | ----------------------- | ---------------------------------- |
| `weekdayUsesTheStandardRate`                  | sexta, campanha ligada  | 2% → `2.00`, regra `STANDARD`      |
| `weekendUsesTheBoostedRate`                   | sábado, campanha ligada | 5% → `5.00`, regra `WEEKEND_BOOST` |
| `cashbackIsCapped`                            | sábado, valor `2000`    | teto `50.00`                       |
| `disabledCampaignDoesNotQuote`                | campanha desligada      | exceção, campanha inativa          |
| `endpointReturnsTheWeekdayQuote`              | MockMvc, sexta          | HTTP `200`, cashback `2.00`        |
| `endpointReturns503WhenTheCampaignIsDisabled` | MockMvc, flag off       | HTTP `503`                         |

- `Clock.fixed(...)` congela a data. O teste não usa `LocalDate.now()` nem `Thread.sleep`.
- Os quatro primeiros testes **nem sobem** Spring Boot. Constroem o service na mão.
- MockMvc chama o controller **dentro do processo**, sem porta HTTP. É mais barato que REST Assured + servidor.
- Esta classe **não** estende `BaseIntegrationTest`. Não há WireMock aqui.

**Pergunta:** o teste da sessão 2 (`cashbackQuoteIsRequestedThroughThePromotionClient`) aceita `STANDARD` **ou** `WEEKEND_BOOST`. Por que a conta exata não ficou naquele teste de integração?

---

## Sessão 8 — Smoke com teto de 500 ms

**Objetivo:** tratar lentidão como falha, mesmo quando o status é `201`. No smoke, “funcionou” inclui “respondeu a tempo”: um checkout que autoriza em 8 segundos já está quebrado para o usuário, mesmo com `201`.

Abra:

1. `src/test/java/com/lab/payments/performance/SmokeSlaExtension.java`
2. `src/test/java/com/lab/payments/performance/SmokePerformanceTest.java`
3. `src/test/java/com/lab/payments/performance/SmokeSlaExtensionTest.java`
4. `src/test/resources/META-INF/services/org.junit.jupiter.api.extension.Extension`

Rode:

```powershell
.\gradlew.bat test -PincludeTags=smoke
```

**O que observar:**

- A extensão está registrada em `META-INF/services`, então vale para **todo** teste com `@Tag("smoke")`, sem `@ExtendWith` em cada classe.
- O primeiro smoke **bem-sucedido** de cada classe é aquecimento e **não** entra no teto de 500 ms.
- `SmokePerformanceTest` força ordem: aquecer → autorizar → consultar. Os métodos ficam na mesma thread.
- `PaymentLifecycleSmokeTest` tem um único método; esse método é o aquecimento da classe.
- Dá para afrouxar o teto com `-Dsmoke.sla.ms=2000` se a máquina estiver lenta. O padrão é 500.
- `HttpFraudCheckClient` comenta a troca de `HttpURLConnection` para o `HttpClient` do JDK: o SLA encontrou gargalo real.

**Pergunta:** por que medir o primeiro launch do app (ou a primeira chamada HTTP) como se fosse o tempo de uso distorce o smoke?

---

## Sessão 9 — Quando falha, em qual gaveta cai

**Objetivo:** ler um relatório de falha sem abrir “screenshot + log” no escuro.

Abra:

1. `src/test/java/com/lab/payments/triage/FailureCategory.java`
2. `src/test/java/com/lab/payments/triage/FailureClassifier.java`
3. `src/test/java/com/lab/payments/triage/FailureTriageExtension.java`
4. `src/test/java/com/lab/payments/triage/FailureTriageExtensionTest.java`

Rode: `FailureTriageExtensionTest`

**O que observar:**

A extensão também está no arquivo de auto-detecção. Em qualquer falha da suite ela imprime uma linha:

```text
FAILURE_TRIAGE category=... test="..." ...
```

| Categoria                   | Leitura prática                                                        |
| --------------------------- | ---------------------------------------------------------------------- |
| `BUSINESS_RULE_ASSERTION`   | A API respondeu; a regra não bateu (`422`, chave duplicada, assertion) |
| `CONTRACT_SCHEMA_MISMATCH`  | JsonUnit reclamou do formato                                           |
| `ENVIRONMENT_INFRA_TIMEOUT` | Timeout, conexão, `503`/`500`                                          |
| `INVALID_TEST_DATA`         | Payload `400` / validação                                              |
| `UNCLASSIFIED`              | Ex.: `NullPointerException` — olhar o código do teste                  |

A falha original **continua** sendo relançada. A triagem só acrescenta o resumo.

Há um cuidado no classificador: o texto `500ms` do SLA **não** pode ser lido como HTTP 500. O teste `latencyBudgetWordingIsNotTreatedAsAnHttp500` protege isso.

**Pergunta:** um `AssertionError` com `expected 201 but was 503` deve ir para regra de negócio ou para infraestrutura? Por quê?

---

## Sessão 10 — Fechar o ciclo: suite inteira e CI

Rode a suite completa:

```powershell
.\gradlew.bat test
```

Depois abra de novo `build/reports/tests/test/index.html` e confira se todas as classes passaram.

Abra `.github/workflows/ci.yml`:

- o CI roda `./gradlew check` em `main` e `develop`;
- JDK Temurin 21;
- os relatórios HTML/XML sobem mesmo se o job falhar (`if: always()`).

**Pergunta final:** quais testes você colocaria no pipeline de cada pull request como porta de entrada, e quais deixaria na regressão completa? Use as tags `smoke`, `contract` e `regression` na resposta.

---

## Mapa de arquivos (cola rápida)

```text
Produto
  PaymentController / PaymentService / GlobalExceptionHandler
  HttpFraudCheckClient          → dependência externa
  CashbackService               → regra com calendário e flag
  InMemoryPaymentRepository     → idempotência atômica

Framework de teste
  BaseIntegrationTest           → sobe Spring + WireMock
  PaymentApiClient              → Page Object HTTP
  PaymentRequestBuilder         → dados únicos por teste
  FailureTriageExtension        → classifica falha
  SmokeSlaExtension             → teto de 500 ms no smoke

Cenários
  PaymentLifecycleSmokeTest
  PaymentApiClientTest
  FraudOutageTriageIntegrationTest
  IdempotentAuthorizationConcurrencyTest
  PaymentContractApprovalTest
  CashbackRoiTest
  SmokePerformanceTest
```

---

## Checklist de saída

Marque quando conseguir explicar **com as suas palavras**, sem olhar o README:

- [ ] A diferença entre testar a tela do checkout e testar `POST /authorize`
- [ ] O papel de `idempotencyKey` e a diferença entre `409` e `503`
- [ ] Por que o WireMock existe neste laboratório
- [ ] Por que o client de API existe (e o que acontece se a rota mudar)
- [ ] Por que cada teste paralelo precisa de chave e cartão próprios
- [ ] O que o Golden Master trava e o que ele ignora
- [ ] Por que o cashback usa `Clock.fixed` em vez do dia real do CI
- [ ] O que a linha `FAILURE_TRIAGE` diz quando um teste quebra
- [ ] O que é um smoke test, o que ele prova neste laboratório e o que ele deixa para a regressão
- [ ] O que é um caso de borda e citar pelo menos três deste laboratório (`400`, `409`, `422`, teto do cashback, `503`…)
- [ ] A diferença entre rodar `-PincludeTags=smoke` e a suite inteira

Se esses pontos estiverem claros, você já consegue ler o restante do código como SDET de API, usando a base que você trouxe de Appium e Selenium.
