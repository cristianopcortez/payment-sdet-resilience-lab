# Payment SDET Resilience Lab — guia em português

Este repositório é um **laboratório de testes de API**. Ele sobe uma API REST pequena de **autorização e liquidação de pagamentos** (Java 21, Spring Boot 3) e, em cima dela, mostra como um SDET de backend testa coisas que o dia a dia de Appium e Selenium costuma deixar de fora: idempotência, falha de rede, contrato JSON, tempo de resposta e regras que mudam com o calendário.

A ideia não é substituir o que você já sabe. É traduzir esse conhecimento para outro tipo de sistema sob teste.

- README original (inglês): [README.md](README.md)
- Roteiro de estudo (o que abrir, o que rodar, o que observar): [ROTEIRO.pt.md](ROTEIRO.pt.md)
- Post do autor: [LinkedIn — Cristiano Cortez](https://www.linkedin.com/posts/cristianocortez_java-springboot-sdet-activity-7540732880507789312-uw8C)

---

## Se você vem de Appium e Selenium, comece por aqui

No teste de UI, o roteiro costuma ser:

1. Abrir o app ou o browser.
2. Localizar um elemento (`id`, `xpath`, accessibility id).
3. Clicar, digitar, esperar.
4. Conferir o que apareceu na tela.

Aqui o “usuário” é um cliente HTTP. Não existe tela, botão nem `driver.findElement`. O teste **envia uma requisição** e **lê a resposta**: código de status, cabeçalhos e JSON.

| O que você já faz em UI | O equivalente neste laboratório |
|---|---|
| Abrir o Chrome ou o app no device | Subir a API Spring Boot numa porta aleatória (`@SpringBootTest`) |
| `driver.get(url)` + clicar em “Pagar” | `POST /api/v1/payments/authorize` com um JSON |
| Page Object (`LoginPage`, `CheckoutPage`) | Endpoint Object (`PaymentApiClient`, `PromotionApiClient`) |
| Test Data Builder / fixtures de usuário | `PaymentRequestBuilder` (valor, moeda, cartão, chave de idempotência) |
| Mock de backend no ambiente de QA | **WireMock**: um servidor HTTP falso que finge ser o serviço de fraude |
| Esperar o spinner sumir (`WebDriverWait`) | Timeout de rede: a API espera no máximo 1 segundo pelo serviço de fraude |
| Screenshot / dump da tela quando falha | Código HTTP + corpo JSON + classificação automática da falha |
| Teste flaky porque a UI demorou | Teste de smoke com orçamento de **500 ms** depois do aquecimento |
| Conferir texto na tela | Conferir `status`, `amount`, `currency` no JSON |
| Suite lenta porque cada teste abre o app | Um único contexto Spring + WireMock compartilhado; testes em paralelo |
| Rodar só o smoke antes do deploy | Tags JUnit: `smoke`, `regression`, `contract` |

A habilidade que você já tem — isolar o teste, controlar dados, não acoplar o caso de teste ao seletor — continua valendo. O que muda é o **oráculo**: em vez de “o botão ficou verde”, o oráculo é “a API devolveu `201` e o pagamento ficou `AUTHORIZED`”.

---

## O que esta API faz, em linguagem de negócio

Imagine o backend de um checkout. O app (ou o site) **não fala com o banco do cartão diretamente**. Ele chama esta API:

1. **Autorizar** um pagamento (`POST /api/v1/payments/authorize`).
2. **Consultar** o pagamento (`GET /api/v1/payments/{transactionId}`).
3. **Estornar** (`POST /api/v1/payments/{transactionId}/refund`).
4. **Cotar cashback** de uma campanha (`POST /api/v1/promotions/cashback`).

Antes de autorizar, a API consulta um **serviço de antifraude** por HTTP. Esse serviço **não existe de verdade** neste repositório. Nos testes, o WireMock ocupa o lugar dele — do mesmo jeito que, em UI, você às vezes aponta o app para um mock em vez do backend de produção.

### Por que pagamento é um bom laboratório de SDET

Em UI, um clique duplicado pode abrir duas telas. Em pagamento, um `POST` duplicado pode **cobrar duas vezes**. Por isso a API exige um campo `idempotencyKey`: se o cliente repetir a mesma chave, a segunda chamada deve falhar com `409 Conflict`, e **não** criar outro pagamento.

Isso é o tipo de regra que um teste de tela sozinho não prova. O app pode até esconder o botão depois do primeiro clique; a API ainda precisa se proteger sozinha.

### Endpoints e respostas que os testes esperam

| Método e caminho | Sucesso | Erros importantes |
|---|---|---|
| `POST /api/v1/payments/authorize` | `201 Created` | `400` dados inválidos, `409` chave repetida, `503` antifraude fora do ar ou lento |
| `GET /api/v1/payments/{transactionId}` | `200 OK` | `404` se o id não existe |
| `POST /api/v1/payments/{transactionId}/refund` | `200 OK` | `404`, `422` se já foi estornado |
| `POST /api/v1/promotions/cashback` | `200 OK` | `400`, `503` se a campanha estiver desligada |

Corpo típico da autorização:

```json
{
  "amount": 100.00,
  "currency": "USD",
  "cardToken": "tok_123",
  "idempotencyKey": "abc-1"
}
```

Códigos HTTP que você vai ver o tempo todo:

| Código | Significado neste projeto |
|---|---|
| `201` | Pagamento criado |
| `200` | Consulta ou estorno ok |
| `400` | O JSON enviado está inválido (valor zero, moeda errada, campo vazio) |
| `404` | Pagamento não encontrado |
| `409` | A mesma `idempotencyKey` já foi usada |
| `422` | A regra de negócio recusou (já estornado) |
| `503` | Dependência indisponível (fraude ou campanha) |

Em Selenium, “falhou” muitas vezes é um `TimeoutException` ou um `AssertionError` de texto. Aqui, o primeiro sinal costuma ser o **status code**.

---

## Como um teste deste repositório funciona, passo a passo

Um teste de integração típico faz isto:

1. O JUnit sobe a aplicação Spring Boot numa porta livre (não precisa estar com `bootRun` ligado).
2. O WireMock sobe em outra porta e responde no lugar do antifraude.
3. O teste monta um JSON com `PaymentRequestBuilder` (chave e cartão **novos**, para não colidir com outro teste).
4. O `PaymentApiClient` envia o `POST` com REST Assured — a biblioteca HTTP deste projeto, no papel que o WebDriver ocupa na UI.
5. O teste lê `statusCode()` e campos do JSON (`transactionId`, `status`).
6. Se algo quebrar, a extensão de triagem imprime **em qual gaveta** a falha caiu.

Você **não precisa** de Appium Server, ChromeDriver nem emulador. Precisa de **JDK 21**. O Gradle baixa o resto.

### Peças novas, com o papel de cada uma

| Peça | Para que serve | Analogia de UI |
|---|---|---|
| **REST Assured** | Montar e disparar HTTP, ler JSON | WebDriver + localizadores, só que para API |
| **WireMock** | Fingir o serviço de fraude: aprovar, devolver 500, atrasar 2,5 s | Mock server / stub de backend |
| **JsonUnit** | Comparar o JSON inteiro com um arquivo “gabarito”, ignorando campos que mudam | Snapshot da tela, ignorando relógio e id dinâmico |
| **AssertJ** | Asserções legíveis (`assertThat(...).isEqualTo(...)`) | `assertEquals` / Hamcrest |
| **JUnit 5 tags** | Separar smoke, regressão e contrato | `@Smoke` / grupos do TestNG |
| **Extensões JUnit** | Código que roda em volta de todo teste (triagem, SLA) | Listener / TestWatcher do TestNG |
| **MockMvc** | Chamar o controller **dentro do processo**, sem abrir porta HTTP | Testar a regra sem abrir o browser |
| **Clock injetável** | “Congelar” a data (sexta vs sábado) | Controlar o relógio do device em vez de esperar o fim de semana |

---

## Os seis cenários, um por um

Cada cenário nasceu numa branch `feature/scenario-...`. Você pode ler o código na pasta indicada. A tabela no final resume tudo; abaixo está o **porquê**.

### 1. Triagem automática de falhas

**Pasta:** `src/test/java/com/lab/payments/triage`  
**Tag:** `regression`

Quando um teste de Selenium falha, alguém precisa abrir o relatório e decidir:

- o produto quebrou?
- o seletor mudou?
- o ambiente caiu?
- o dado de teste estava errado?

Neste laboratório, a extensão `FailureTriageExtension` faz essa primeira leitura sozinha e imprime uma linha no relatório, por exemplo:

```text
FAILURE_TRIAGE category=ENVIRONMENT_INFRA_TIMEOUT test="..." ...
```

As gavetas são:

| Categoria | O que costuma significar | Exemplo neste lab |
|---|---|---|
| `BUSINESS_RULE_ASSERTION` | A API respondeu, mas a regra de negócio não bateu | Esperava `201` e veio `422` porque o pagamento já estava estornado |
| `CONTRACT_SCHEMA_MISMATCH` | O formato do JSON mudou | Campo sumiu, tipo mudou, JsonUnit reclamou |
| `ENVIRONMENT_INFRA_TIMEOUT` | Rede, timeout ou 5xx | Antifraude devolveu 500 ou demorou demais |
| `INVALID_TEST_DATA` | O próprio teste mandou payload inválido | `amount: 0`, moeda `"US"`, token vazio → `400` |
| `UNCLASSIFIED` | Não deu para encaixar | Precisa de olho humano |

O teste de integração também prova um comportamento de produto: se o antifraude **estoura o tempo** ou devolve **5xx**, a API responde `503` e **não grava** o pagamento. A segunda tentativa com a mesma chave também dá `503`, e não `409` — porque nada foi persistido.

Para quem vem de UI: é o equivalente a distinguir “o botão não apareceu porque o app quebrou” de “o ambiente de QA estava fora”.

### 2. Cliente de API (o Page Object do mundo REST)

**Pasta:** `src/test/java/com/lab/payments/client`  
**Tag:** `regression`

Em Selenium, se cada teste escreve `driver.findElement(By.xpath("//button[@id='pay']"))`, qualquer mudança de layout quebra a suite inteira.

Aqui o risco equivalente é espalhar isto em todo teste:

```text
given().body("{...}").post("/api/v1/payments/authorize");
```

O `PaymentApiClient` concentra:

- o caminho (`/api/v1/payments/authorize`, `/refund`, etc.);
- os cabeçalhos JSON;
- um `X-Request-Id` novo a cada chamada;
- a leitura do `transactionId` na resposta.

O teste fica parecido com um fluxo de Page Object:

```text
autorizar → pegar o id → consultar → estornar → tentar estornar de novo (espera 422)
```

Se a rota mudar de `/api/v1` para `/api/v2`, você altera o cliente, não dezenas de casos.

### 3. Performance da suite, dados isolados e concorrência

**Pasta:** `src/test/java/com/lab/payments/support`  
**Tags:** `smoke`, `regression`

Três problemas clássicos de framework aparecem juntos:

**a) Subir o “app” uma vez só.**  
Abrir o Chrome a cada teste deixa a suite lenta. Aqui, `BaseIntegrationTest` sobe **um** Spring Boot e **um** WireMock para todas as classes de integração. É o equivalente a reutilizar a sessão do driver com cuidado.

**b) Dados que não colidem.**  
A suite roda em **paralelo** (várias classes e métodos ao mesmo tempo). Se dois testes usarem a mesma `idempotencyKey`, um deles toma `409` sem ter culpa. Por isso o `PaymentRequestBuilder` gera chave e `cardToken` novos em cada `build()`. É o mesmo cuidado de não reutilizar o mesmo usuário de login em testes paralelos de UI.

**c) Doze threads, uma chave só.**  
O teste `IdempotentAuthorizationConcurrencyTest` dispara **12 autorizações ao mesmo tempo** com a **mesma** chave. O resultado esperado é rígido:

- exatamente **1** resposta `201`;
- exatamente **11** respostas `409`;
- um único `transactionId` consultável.

Isso prova que a API é segura sob corrida — o tipo de bug que um teste sequencial de “clicar duas vezes” pode não pegar, se o segundo clique só acontecer depois que a primeira tela já atualizou.

Há um detalhe de isolamento: o WireMock é compartilhado, então os testes de integração usam `@ResourceLock("wiremock")`. Sem isso, um teste poderia trocar o stub de fraude no meio da chamada de outro. Em UI, o paralelo equivalente seria dois testes mexendo no mesmo usuário ao mesmo tempo.

### 4. Smoke com teto de latência (500 ms)

**Pasta:** `src/test/java/com/lab/payments/performance`  
**Tag:** `smoke`

Smoke, neste contexto, é o conjunto mínimo que responde: **“a API está de pé e o fluxo principal funciona?”** — autorizar, consultar, estornar.

Além de passar ou falhar, cada chamada de smoke (depois de um aquecimento) precisa terminar em **menos de 500 ms**. A extensão `SmokeSlaExtension` mede isso. O primeiro teste smoke de cada classe é tratado como aquecimento (JVM, Spring e HTTP ainda “frios”), no mesmo espírito de não medir o primeiro launch do app como se fosse o tempo real de uso.

Por que isso importa: uma API pode devolver `201` e ainda assim estar lenta demais para o checkout. Em UI você sente isso no spinner; em API o número precisa estar no teste.

Esse guarda de 500 ms também revelou um gargalo real no `HttpURLConnection` e motivou a troca para o `HttpClient` do JDK. Ou seja: o teste de performance aqui não é enfeite; ele já encontrou problema de implementação.

Para rodar só o smoke:

```bash
./gradlew test -PincludeTags=smoke
```

No Windows, use `gradlew.bat` no lugar de `./gradlew`.

### 5. Teste de aprovação / Golden Master (contrato do JSON)

**Pasta:** `src/test/java/com/lab/payments/approval`  
**Arquivos gabarito:** `src/test/resources/approval/`  
**Tag:** `contract`

Em UI, às vezes você compara a tela com um screenshot de referência. O risco é o teste quebrar porque o relógio mudou ou porque um id novo apareceu.

Aqui o “screenshot” é um JSON aprovado, por exemplo:

```json
{
  "amount": 125.50,
  "currency": "EUR",
  "status": "AUTHORIZED"
}
```

O teste chama a API, pega o JSON real e compara com esse arquivo usando JsonUnit. Os campos que **sempre mudam** são ignorados de propósito:

- `transactionId` (UUID novo a cada pagamento);
- `createdAt` e `refundedAt` (timestamps).

O que fica travado é o que o contrato promete ao cliente: valor, moeda e status. Se alguém renomear `status` para `paymentStatus`, ou passar a devolver o valor como texto, o teste de contrato quebra — mesmo que o fluxo “funcione”.

Isso é manutenção de contrato: o consumidor da API (app, outro serviço) depende do formato, não só do código 200.

### 6. ROI em regra volátil (cashback)

**Pasta:** `src/test/java/com/lab/payments/roi`  
**Tag:** `regression`

O cashback muda com:

- o **dia da semana** (2% em dia útil, 5% no fim de semana);
- um **teto** de R$/US$ 50;
- uma **chave liga/desliga** (`promotions.cashback.enabled`).

Se você testasse isso só pelo caminho completo — subir API, WireMock, esperar o calendário real — o resultado dependeria de **que dia o CI rodou**. Sexta passaria com 2%; sábado, com 5%. Isso é o equivalente a um teste de UI que só passa “se a promoção do fim de semana estiver no ar”.

`CashbackRoiTest` faz outra coisa:

1. Constrói o `CashbackService` na mão, com `Clock.fixed` numa **sexta** ou num **sábado**.
2. Liga ou desliga a campanha nas propriedades.
3. Confere a conta (2.00, 5.00, teto 50.00).
4. Para o HTTP da campanha desligada, usa `MockMvc` **sem** subir servidor: o controller responde `503` no mesmo processo.

Esses testes terminam em milissegundos, não dependem de rede e não usam `Thread.sleep`. O retorno (ROI) está em cobrir uma regra instável com o teste mais barato que ainda dá confiança. O fluxo ponta a ponta continua útil para o caminho feliz da API; ele é caro demais para cada variação de calendário.

---

## Mapa rápido dos cenários

| # | Cenário | Pacote | O que prova | Tag |
|---|---|---|---|---|
| 1 | Triagem de falhas | `triage` | Classifica a falha. Timeout e 5xx de fraude viram `503` e não gravam pagamento | `regression` |
| 2 | Cliente de API | `client` | Testes não espalham URL nem JSON cru | `regression` |
| 3 | Otimização do framework | `support` | Builder de request, um contexto compartilhado, idempotência sob 12 threads | `smoke`, `regression` |
| 4 | Performance do smoke | `performance` | Depois do aquecimento, cada smoke cabe em 500 ms | `smoke` |
| 5 | Teste de aprovação | `approval` | JSON gabarito, ignorando id e timestamps | `contract` |
| 6 | ROI do módulo volátil | `roi` | Relógio fixo e flag da campanha, sem fluxo ponta a ponta | `regression` |

---

## Como a aplicação está organizada

```text
web / promotions     → controllers HTTP, DTOs, erros no formato ProblemDetail
        |
service              → PaymentService: idempotência, antifraude, regras de estorno
        |                         \
repository           → guarda pagamentos em memória (mapa concorrente)
                         gateway → chama o antifraude por HTTP
                                   (timeout curto; 5xx vira "fraude indisponível")
```

O repositório em memória existe para o laboratório ser leve: não há banco para instalar. Em um serviço real haveria PostgreSQL ou similar; as ideias de teste (idempotência, contrato, stub da dependência) continuam as mesmas.

Configuração padrão em `src/main/resources/application.yml`:

- antifraude em `http://localhost:9099` (nos testes, essa URL é trocada pela porta do WireMock);
- timeout de conexão 500 ms, leitura 1 s;
- cashback ligado, 2% no dia útil, 5% no fim de semana, teto 50.

---

## Como rodar

Requisito: **JDK 21**. O Gradle resolve o toolchain sozinho se o Java estiver instalado.

Na raiz do projeto:

```bash
# Windows (PowerShell)
.\gradlew.bat test
.\gradlew.bat test -PincludeTags=smoke
.\gradlew.bat test -PincludeTags=smoke,contract
.\gradlew.bat test -PexcludeTags=regression
.\gradlew.bat bootRun

# Git Bash / Linux / macOS
./gradlew test
./gradlew test -PincludeTags=smoke
./gradlew bootRun
```

- `test` roda a suite inteira, em paralelo.
- `-PincludeTags=smoke` roda só o que está marcado como smoke.
- `-PincludeTags=smoke,contract` roda smoke **ou** contrato.
- `-PexcludeTags=regression` roda tudo, menos regressão.
- `bootRun` sobe a API de verdade em `http://localhost:8080`, se você quiser chamar com Postman ou curl. Os testes **não dependem** disso: eles sobem a API sozinhos.

Relatórios:

- HTML: `build/reports/tests/test/index.html`
- XML: `build/test-results/test/`

No relatório, procure a linha `FAILURE_TRIAGE` quando algum teste falhar.

### Tags

| Tag | Quando usar |
|---|---|
| `smoke` | Caminho mínimo: a aplicação sobe e o ciclo autorizar → consultar → estornar responde |
| `regression` | Regras, erros, concorrência, cliente, cashback |
| `contract` | Formato do JSON (Golden Master) |

---

## Integração contínua

O workflow `.github/workflows/ci.yml` roda `./gradlew check` em push e pull request para `main` e `develop`, com Temurin 21. Os relatórios JUnit sobem como artefato do GitHub Actions.

---

## Onde o teste exploratório humano continua necessário

Os Golden Masters travam valor, moeda e status, e ignoram `transactionId` e os timestamps. Ainda falta uma pessoa quando o oráculo **não cabe num arquivo**:

- texto da campanha, virada de meia-noite / fuso, e exceções de marketing que o relógio fixo não modela;
- se a mensagem de erro (`ProblemDetail`) é clara o bastante para o suporte agir;
- comportamento de emissor e bandeira que um stub do WireMock não representa;
- julgamento em incidente: qual gaveta de falha atacar primeiro, e se o resultado visível para o cliente é aceitável.

Automação aqui protege regra, contrato e resiliência. Ela não substitui o olhar de quem usa o produto.

---

## Estratégia de branches (Gitflow)

O histórico do projeto segue Gitflow estrito: branches de feature isoladas, merge com `--no-ff`, release `v1.0.0`.

| Branch | Para que serve | Nasce de | Entra em |
|---|---|---|---|
| `main` | Só o que está pronto para produção, com tag | — | — |
| `develop` | Integração das features prontas | `main` | `main` (via `release/*`) |
| `feature/*` | Uma capacidade ou cenário de teste | `develop` | `develop` (`--no-ff`) |
| `release/*` | Estabilizar uma versão | `develop` | `main` e `develop` |
| `hotfix/*` | Correção urgente em produção | `main` | `main` e `develop` |

Commits no padrão Conventional Commits, em inglês (`feat:`, `fix:`, `test:`, `build:`, `docs:`, `chore:`).

---

## Por onde continuar

O passo a passo de estudo — o que abrir no IntelliJ, qual classe rodar e o que observar em cada teste — está em [ROTEIRO.pt.md](ROTEIRO.pt.md).

Se um teste falhar, comece pelo **status HTTP** e pela linha `FAILURE_TRIAGE`. Isso substitui, neste laboratório, o hábito de abrir o screenshot e o log do Appium para decidir se o problema é produto, ambiente ou dado.
