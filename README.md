# Cobyte

Plataforma SaaS B2B de gestão de chamados, com isolamento de dados por empresa contratante e triagem por IA contextualizada ao negócio. Reúne abertura por texto ou áudio, triagem por IA local, atendimento com chat, controle de SLA, notificações e avaliação do atendimento.

## Funcionalidades

- Cadastro público de CLIENTE com busca por CNPJ exato de empresa existente. A conta nasce vinculada e pendente; o SUPORTE ou ADMIN da própria empresa aprova o acesso antes do login.
- Abertura de chamados com evidência obrigatória e opção de transcrever áudio. O relato transcrito pode ser revisado antes do envio.
- O botão de gravação mostra pausa enquanto captura áudio e volta ao microfone quando pausado, permitindo retomar a gravação.
- Triagem com categoria, prioridade, título técnico sugerido, sintoma e impacto operacional. Dados insuficientes ficam sinalizados para revisão.
- Chat com identificação do autor, foto, anexos e mensagens internas do suporte.
- Técnicos participantes podem marcar “Nota interna — somente suporte” antes de enviar. Essas mensagens são destacadas na conversa, não aparecem para clientes e não contam como primeira resposta do SLA. Após enviar, o campo volta ao modo de mensagem pública.
- Participação de mais de um técnico no atendimento.
- Fluxo controlado de status, cancelamento com justificativa e avaliação de 1 a 5 estrelas pelo solicitante.
- Resolução exige descrição da solução e novos arquivos de comprovação, salvos com técnico e data. Reaberturas preservam as evidências e exigem uma nova comprovação para resolver novamente.
- SLA pausado enquanto o chamado aguarda o solicitante. A resposta do cliente retoma o atendimento e a contagem do prazo.
- Notificações no sino e em uma página própria, preferências, e-mails com contexto e Web Push opcional por dispositivo.
- Alertas específicos para chamados críticos e para prazos de SLA com até uma hora restante.
- Dashboard operacional, histórico, filtros e relatórios com exportação CSV/PDF. Dashboard de gestão do ADMIN com rankings de avaliação e resolução por suporte e de solicitações por cliente. Os principais problemas da empresa aparecem em ordem decrescente de ocorrências, com desempate alfabético.
- Perfil com edição de dados, foto com recorte e zoom, layout responsivo e alteração de senha. O salvamento da foto aguarda sua preparação e confirma o perfil e a leitura da imagem na API antes de mostrar sucesso.
- Recuperação de senha por e-mail em três etapas: solicitar o código, validá-lo na tela “Confira seu e-mail” e cadastrar a nova senha na próxima tela. O código de 6 dígitos expira em 10 minutos e fica bloqueado após 5 erros. A validação gera uma autorização temporária de uso único; a troca da senha revoga as sessões anteriores.
- Administração de usuários, perfis, vínculos de empresa e exclusão definitiva de chamados e registros associados.
- O assistente de preenchimento permite salvar ramo, regime de funcionamento, sistemas essenciais, sistemas internos e particularidades por empresa. O ADMIN pode salvar um preenchimento parcial e retomá-lo depois, inclusive o ramo personalizado “Outro”. Use **Salvar dados do assistente** para guardar os campos; para alterar a triagem, gere o rascunho, revise e clique em **Salvar diretrizes**. As diretrizes anteriores permanecem em uso até essa confirmação.
- Skeletons responsivos indicam o carregamento de listagens, indicadores, detalhes, relatórios e configurações, com suporte a leitores de tela e preferência por movimento reduzido.

### Perfis de acesso

| Perfil | Uso principal |
| --- | --- |
| CLIENTE | Abrir e acompanhar seus chamados, consultar chamados da empresa e interagir nos atendimentos permitidos. |
| SUPORTE | Atender chamados, participar como técnico, confirmar classificação, acompanhar métricas e vincular clientes pendentes. |
| SUPER_ADMIN | Gerenciar empresas contratantes e criar o administrador inicial. Não participa dos chamados nem possui visão operacional global. |
| ADMIN | Dashboard de gestão; gerenciar usuários, perfis, clientes pendentes, diretrizes de IA, SLA e exclusões da própria empresa; consultar avaliações, desempenho e auditoria, além do atendimento completo em somente leitura, incluindo notas internas e evidências de resolução. Não altera status, reabre, assume ou envia mensagens nos chamados. |

O cliente não altera a própria empresa no perfil. O cadastro público cria contas CLIENTE; contas CLIENTE e SUPORTE são gerenciadas pelo ADMIN da própria empresa. O SUPER_ADMIN provisiona o administrador inicial. ADMIN, SUPORTE e CLIENTE exigem vínculo empresarial; SUPER_ADMIN não possui empresa. Não há credenciais padrão documentadas para acesso.

## Tecnologias e estrutura

| Parte | Tecnologias |
| --- | --- |
| API | Java 17, Spring Boot 4.1.1, Spring Security/JWT, JPA, Validation, Mail e SpringDoc OpenAPI |
| Frontend | React 19, Vite 8, React Router, Axios, Lucide e CSS por área |
| Banco | PostgreSQL, local ou hospedado, como Neon |
| Triagem | Spring AI e Ollama local, com modelo configurável |
| Transcrição | Python 3.12, FastAPI, Uvicorn, Faster-Whisper e PyAV |

```text
Cobyte/
├── cobyte-api/
│   ├── src/main/java/com/cobyte/api/
│   ├── src/main/resources/application.yml
│   ├── src/test/
│   ├── stt-service/
│   ├── iniciar-api.cmd
│   └── iniciar-api.ps1
├── cobyte-web/
│   ├── src/
│   ├── public/
│   └── package.json
├── bancoDeDados/
│   └── cobyte.sql
├── Figma/
│   └── Figma.txt
└── relatos/
    ├── audios_gerados/
    ├── DadosTeste.csv
    └── novos_relatos.txt
```

O frontend usa a API para autenticação, chamados e transcrição. A API acessa o PostgreSQL, o Ollama e o serviço Python. Os arquivos em `relatos/` são material de teste manual; não são necessários para executar a aplicação.

## Executar no Windows

Os comandos abaixo são para PowerShell. Abra terminais separados para os serviços e parta da raiz do repositório em cada etapa.

### Pré-requisitos

- Git.
- JDK 17 ou superior.
- Node.js compatível com o Vite instalado: `20.19+` na linha 20, ou `22.12+`.
- Python 3.12 com o launcher `py`.
- PostgreSQL acessível e um banco criado, ou conexão de um banco hospedado.
- Ollama instalado para a triagem.
- Mailpit opcional para visualizar e-mails localmente.

O Maven Wrapper está no projeto; não é necessário instalar o Maven separadamente. O primeiro preparo precisa de internet para baixar dependências e modelos.

### 1. Preparar o Ollama

Com o Ollama em execução, instale o modelo padrão da API, Qwen 2.5 7B:

```powershell
ollama pull qwen2.5:7b
ollama list
```

O padrão do código é `qwen2.5:7b`. A variável `OLLAMA_MODEL` permite substituí-lo; se estiver definida no `.env` ou no IntelliJ IDEA, use `qwen2.5:7b` para manter esse modelo. O nome configurado deve coincidir com um modelo instalado na máquina que executa o Ollama.

A triagem permite até 60 segundos no total, com limite de leitura HTTP de 55 segundos. Esses prazos podem ser ajustados por `IA_TIMEOUT_MS` e `IA_HTTP_READ_TIMEOUT_MS`, mantendo o HTTP abaixo do prazo total. O envio pelo front-end aguarda até 90 segundos para upload e persistência, mas não espera a classificação: a IA processa depois da confirmação do chamado. O modelo permanece carregado por 15 minutos após a chamada, reduzindo recargas entre atendimentos e mantendo a memória ocupada nesse período. O fallback por regras continua ativo. Uma resposta preenchida pela IA ainda pode estar incorreta; o suporte deve conferir a classificação e os avisos de revisão.

### 2. Preparar e iniciar a transcrição

Antes da primeira execução, prepare `cobyte-api/.env` conforme a etapa 3 e preencha `STT_INTERNAL_API_KEY` com uma chave aleatória de pelo menos 32 bytes. A API Java e o STT precisam usar o mesmo valor. O inicializador do STT lê essa chave automaticamente do `.env` da API; não é necessário gerá-la novamente a cada reinicialização do computador.

```powershell
cd cobyte-api/stt-service
.\iniciar.cmd
```

O inicializador prepara a `.venv` com Python 3.12, instala dependências quando necessário, provisiona o modelo Whisper `small` e inicia o serviço. O primeiro download pode demorar.

Para preparar manualmente, execute uma linha por vez:

```powershell
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe preparar_modelo.py
.\iniciar.cmd
```

Não copie a `.venv` de outra máquina: recrie-a após clonar o projeto. Se a pasta existente usar outra versão de Python, renomeie-a antes de preparar novamente.

Para validar a configuração sem iniciar o servidor nem exibir a chave:

```powershell
.\.venv\Scripts\python.exe iniciar.py --validar
```

As rotas `/health`, `/docs` e `/transcrever` exigem o cabeçalho `X-Internal-Api-Key`. Uma consulta autenticada a `/health` deve indicar `model_loaded: true`. A API Java envia a chave nas chamadas ao STT; o navegador não precisa conhecê-la. Consulte também o [README do STT](cobyte-api/stt-service/README.md).

A transcrição carrega o modelo localmente, sem baixá-lo durante as requisições. Para usar uma pasta já provisionada, configure `STT_MODEL_PATH` no ambiente do serviço Python; ela precisa conter `model.bin`, `config.json` e `tokenizer.json`.

### 3. Configurar e iniciar a API

```powershell
cd cobyte-api
.\iniciar-api.cmd
```

Na primeira execução sem configuração, o inicializador cria `cobyte-api/.env` e encerra pedindo o preenchimento dos dados. Edite esse arquivo e execute o comando novamente.

O formato aceito pelo inicializador é `NOME: valor` ou `NOME=valor`. Exemplo com valores fictícios:

```dotenv
DB_URL: jdbc:postgresql://localhost:5432/cobyte
DB_USERNAME: postgres
DB_PASSWORD: SUA_SENHA_DO_BANCO
JWT_SECRET: SUBSTITUA_POR_UMA_CHAVE_ALEATORIA_DE_NO_MINIMO_32_BYTES

OLLAMA_BASE_URL: http://localhost:11434
OLLAMA_MODEL: qwen2.5:7b
STT_SERVICE_URL: http://localhost:8000
STT_INTERNAL_API_KEY: SUBSTITUA_POR_UMA_CHAVE_ALEATORIA_DE_NO_MINIMO_32_BYTES
CORS_ALLOWED_ORIGINS: http://localhost:5173
FRONTEND_URL: http://localhost:5173
UPLOADS_ARMAZENAMENTO: banco

WEB_PUSH_PUBLIC_KEY:
WEB_PUSH_PRIVATE_KEY:
WEB_PUSH_SUBJECT:
```

Substitua os exemplos pelas configurações da sua máquina. No Neon, utilize a URL JDBC do seu banco e o SSL exigido pela conexão, por exemplo `jdbc:postgresql://SEU_HOST/SEU_BANCO?sslmode=require`.

A chave JWT precisa ter pelo menos 32 bytes. O `.env` é privado e ignorado pelo Git; não coloque credenciais reais em arquivos versionados.

Valide apenas a configuração, sem iniciar a API:

```powershell
.\iniciar-api.cmd -ValidarConfiguracao
```

O inicializador usa a própria pasta para localizar os arquivos, sem depender de um caminho como `C:\Users\nome-do-usuario\...`. Ele inicia somente a API: Ollama, STT e Mailpit são serviços separados.

#### Executar pelo IntelliJ IDEA

Abra o módulo `cobyte-api` como projeto Maven, selecione o JDK e execute `com.cobyte.api.CobyteApiApplication`.

Configure as variáveis em **Run/Debug Configurations → Environment variables**. Os nomes são os mesmos do exemplo acima, mas os valores devem ser preenchidos no formato esperado pelo IntelliJ.

O Spring Boot não lê automaticamente o `.env` pelo inicializador quando a aplicação é executada diretamente pelo IntelliJ. Portanto, configure o ambiente da execução na IDE ou utilize `iniciar-api.cmd`. Reinicie a API após mudar suas variáveis.

### 4. Iniciar o frontend

```powershell
cd cobyte-web
npm ci
npm run dev
```

O frontend usa `http://localhost:8080` como endereço padrão da API. Para outro endereço, crie `cobyte-web/.env.local` com:

```dotenv
VITE_API_URL=http://localhost:8080
```

Configure `CORS_ALLOWED_ORIGINS` na API com as origens exatas autorizadas, separadas por vírgula, sem curingas, caminhos ou barra final. Para desenvolvimento, inclua `http://localhost:5173`; se acessar por `127.0.0.1`, inclua essa origem separadamente. Sem configuração, nenhuma origem adicional é liberada automaticamente.

Se publicar na Vercel, use `cobyte-web` como **Root Directory**. Para exibir um link de contato, configure `VITE_EMAIL_SUPORTE` com o endereço público da equipe.

Informe a URL base sem `/api`. Reinicie o Vite após alterar o arquivo. Variáveis `VITE_*` são públicas e incorporadas no build; nunca coloque senhas, segredo JWT ou chave privada de push nelas.

### Frontend na Vercel e serviços locais

Configure `VITE_API_URL` na Vercel com a URL HTTPS do túnel que encaminha para a API local na porta 8080. Inclua a origem exata do site em `CORS_ALLOWED_ORIGINS` e configure `FRONTEND_URL` com o endereço público do frontend. Reinicie a API ao alterar seu `.env` e faça um novo deploy do frontend ao alterar `VITE_API_URL` ou publicar mudanças no código.

Com ngrok, o cliente Axios em `cobyte-web/src/services/api.js` envia o cabeçalho necessário para evitar a página intermediária do túnel. As fotos da API também são carregadas por esse cliente, como imagens binárias. API, túnel, Ollama e STT precisam continuar em execução no computador para disponibilizar suas funcionalidades.

## Endereços locais

| Serviço | Endereço |
| --- | --- |
| Aplicação web | [http://localhost:5173](http://localhost:5173) |
| API | [http://localhost:8080](http://localhost:8080) |
| Swagger da API | [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) |
| Contrato OpenAPI | [http://localhost:8080/api-docs](http://localhost:8080/api-docs) |
| Saúde do STT | [http://127.0.0.1:8000/health](http://127.0.0.1:8000/health) |
| Ollama | http://localhost:11434 |
| Mailpit, quando iniciado | [http://localhost:8025](http://localhost:8025) |

### E-mails e Web Push

A configuração de e-mail local aponta para SMTP em `localhost:1025`. O Mailpit captura as mensagens e permite consultá-las pela interface na porta 8025.

O inicializador do STT procura o Mailpit nas pastas locais previstas e também aceita `MAILPIT_PATH`, com o caminho do executável. Se ele não estiver disponível, o STT continua funcionando. Para outro servidor SMTP, configure `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH` e `MAIL_STARTTLS_ENABLE` no ambiente da API.

O Web Push é opcional. Preencha as três variáveis `WEB_PUSH_PUBLIC_KEY`, `WEB_PUSH_PRIVATE_KEY` e `WEB_PUSH_SUBJECT` com um par VAPID e um assunto válido, como um contato `mailto:`. Cada navegador precisa autorizar e ativar as notificações do dispositivo. A autorização do navegador é separada das preferências de e-mail.

Para links de notificações e e-mails em outro endereço, configure `FRONTEND_URL` na API. O frontend de produção precisa usar HTTPS.

A recuperação usa o mesmo SMTP das notificações. Com Mailpit, o e-mail fica na caixa local de testes; para entrega em caixas externas, configure um servidor SMTP real. O usuário valida o código em `/esqueci-senha` antes de acessar `/redefinir-senha`, que contém somente os campos de nova senha e confirmação. A API emite uma autorização aleatória válida por até 5 minutos, limitada também à expiração original do código, para permitir essa troca. Código e autorização são de uso único e armazenados somente como assinaturas HMAC-SHA256 vinculadas à conta. A tabela `recuperacao_senha` registra também expirações e tentativas. A assinatura usa o segredo do backend; trocar `JWT_SECRET` invalida as recuperações pendentes. Uma nova solicitação substitui a anterior. Os endpoints públicos `/api/auth/esqueci-senha`, `/api/auth/validar-codigo-recuperacao` e `/api/auth/redefinir-senha` possuem limite de requisições. A confirmação da solicitação não informa se o e-mail existe.

### Arquivos e banco compartilhado

`UPLOADS_ARMAZENAMENTO=banco` armazena os arquivos de forma compartilhada no banco. Isso permite acessar as evidências e fotos em máquinas diferentes que usam o mesmo banco.

O modo `local` usa as pastas configuradas por `UPLOADS_DIRETORIO` e `UPLOADS_DIRETORIO_FOTOS`. Compartilhar apenas o banco não replica esses arquivos entre computadores.

O arquivo [bancoDeDados/cobyte.sql](bancoDeDados/cobyte.sql) documenta o banco e suas tabelas em SQL puro. Ele é apenas uma referência. A configuração da aplicação usa `DB_URL`, `spring.jpa.hibernate.ddl-auto=update` e mantém o Flyway desabilitado.

## Triagem em segundo plano

O POST /api/chamados confirma chamado, evidências e tarefa na mesma transação e retorna 201 com triagemStatus=PENDENTE. O navegador abre os detalhes após o upload e a persistência, sem esperar o Ollama.

Um worker dedicado verifica a fila a cada 3 segundos, reserva uma tarefa e consulta a IA fora de transações de banco. O snapshot das diretrizes da empresa é preservado desde a abertura. Estados: PENDENTE, PROCESSANDO, CONCLUIDA, DISPENSADA e FALHOU. Registros anteriores mantêm o estado nulo.

A reserva dura pelo menos 5 minutos (ou o timeout da IA mais 60 segundos, se maior). Após uma interrupção, outro worker retoma a tarefa quando a reserva expirar. Um token impede um worker antigo de aplicar seu resultado depois da retomada. São no máximo 3 tentativas, com 30 e 60 segundos de espera entre falhas. Depois disso o chamado permanece salvo para classificação manual, sem prioridade inventada.

Cancelamentos, classificações e alterações humanas de status, categoria ou prioridade feitas durante a inferência são preservados. Os detalhes atualizam somente os dados do chamado enquanto a triagem está pendente, sem baixar novamente mensagens e anexos.

| Variável opcional da API | Padrão | Uso |
| --- | --- | --- |
| IA_QUEUE_ENABLED | true | Ativa o worker. Desligar deixa as tarefas aguardando um worker habilitado; não restaura o fluxo síncrono. |
| IA_QUEUE_INTERVAL_MS | 3000 | Intervalo de verificação da fila, em milissegundos. |

A fila é compartilhada por instâncias da API no mesmo banco. Cada instância executa uma tarefa por vez. O tempo de espera depende da carga e da capacidade do Ollama.

## Banco existente e atualização no Neon

Não execute o SQL completo de referência sobre um banco com dados. Faça backup e aplique apenas os scripts incrementais ainda pendentes, revisando seus comentários:

1. 001_saas_papeis_e_aprovacao.sql: papéis e aprovação. Configure email_principal para selecionar o primeiro SUPER_ADMIN; revise o destino dos usuários antigos sem vínculo antes de usar em dados reais.
2. 002_saas_sla_e_instrucoes_ia.sql: SLA por empresa e diretrizes.
3. 003_saas_contexto_triagem.sql: auditoria do contexto aplicado pela IA.
4. 004_saas_dados_assistente.sql: campos do assistente de preenchimento.
5. 005_saas_auditoria.sql: auditoria empresarial.
6. 006_evidencias_resolucao.sql: comprovação da resolução.
7. 007_indices_consultas_chamados.sql: índices de leitura.
8. 008_triagem_segundo_plano.sql: colunas e índice da fila durável.

Em uma instalação que já está no último esquema anterior, aplique **008** no SQL Editor do Neon antes de reiniciar a API; aplique **007** também se ainda estiver pendente. O script 008 não reclassifica chamados antigos nem remove dados. Depois publique/reinicie a API e o frontend compatíveis. Flyway continua desabilitado; o controle de execução dos scripts ainda é manual.

## Relatórios e atualização das telas

O SUPORTE pode baixar relatórios CSV em UTF-8 e PDF. Os arquivos identificam empresa, técnico, intervalo de abertura e data de geração. A lista exportada respeita os filtros de abertura e técnico; o ano selecionado vale para a evolução mensal, como na tela. CSV neutraliza fórmulas em textos do usuário. PDF é gerado como texto, com paginação e biblioteca carregada somente ao exportar.

As listagens usam paginação e filtros no servidor, com 20 itens por página. A revisão compartilhada no banco é verificada a cada 5 segundos enquanto a aba está visível; mudanças atualizam os dados sem F5, preservando filtros e seleção. Gráficos operacionais existentes usam uma projeção enxuta de dados; nem todos os gráficos têm agregação no servidor. O dashboard de gestão do ADMIN possui agregações e rankings da própria empresa.

## Regras do atendimento

- O chamado começa em Aberto e entra em Em análise antes do atendimento.
- Categoria e prioridade precisam ser definidas e salvas antes de avançar para o atendimento.
- A prioridade só pode ser alterada em Em análise.
- Em atendimento não retorna para Em análise.
- Aguardando solicitante pausa o SLA; uma resposta do cliente retoma Em atendimento.
- Resolvido pode ser fechado ou reaberto para atendimento. Fechado e Cancelado são estados finais.
- O cancelamento exige justificativa.
- A abertura da conversa confirma a leitura individual até a última mensagem carregada, quando a aba está visível. Mensagens posteriores e notas internas não visíveis ao cliente não entram nessa confirmação.
- Chamados cancelados exibem “Cancelado” na prioridade e na categoria nas telas, filtros e agrupamentos do frontend. A classificação original permanece no banco.
- A exclusão pelo ADMIN é definitiva no banco e remove os registros vinculados ao chamado. E-mails já entregues, cópias baixadas e backups não são recolhidos. A limpeza de arquivos locais ocorre no servidor e eventuais falhas são informadas.

A API verifica as permissões; ocultar um botão no frontend não substitui a autorização do servidor.

### Tabelas auxiliares

- politica_sla: padrões gerais de primeira resposta e resolução; prioridades ausentes são inicializadas sem sobrescrever valores existentes. Referências de resolução: 120, 240, 720 e 2880 minutos para Crítica, Alta, Média e Baixa.
- empresa_politica_sla: personaliza ambos os prazos por empresa e prioridade, com precedência sobre os padrões. Alterações de configuração não recalculam chamados antigos em lote. A abertura e a troca de prioridade usam a política vigente. Melhoria e prioridade indefinida não recebem SLA.
- empresa: guarda diretrizes de IA e dados do assistente.
- registro_auditoria: registra alterações empresariais.
- chamado.triagem_*: fila durável da triagem inicial e snapshot do contexto empresarial.
- `pausa_sla`: registra os intervalos em que o atendimento aguarda o solicitante.
- `leitura_chamado`: guarda a última mensagem lida por usuário e chamado; fica vazia enquanto nenhuma conversa com mensagens tiver sido confirmada.
- `inscricao_push`: guarda os navegadores autorizados para Web Push; depende da configuração VAPID e da ativação no dispositivo.
- A antiga fila `email_pendente` foi retirada do modelo e do SQL de referência. Os e-mails atuais são enviados depois do commit, sem fila persistente ou reenvio automático. Uma tabela antiga já existente no banco não é apagada automaticamente; nenhum script de remoção é executado pelo inicializador.

## Validação do código

Na pasta `cobyte-api`:

```powershell
.\mvnw.cmd compile -DskipTests
```

Na pasta `cobyte-web`:

```powershell
npm run lint
npm test
npm run build
```

Para executar as suítes de teste, separadamente:

```powershell
# Dentro de cobyte-api
.\mvnw.cmd test "-Dtest=*Test,*Tests"

# Dentro de cobyte-web
npm test

# Dentro de cobyte-api/stt-service, com as dependências de desenvolvimento
.\.venv\Scripts\python.exe -m pip install -r requirements-dev.txt
.\.venv\Scripts\python.exe -m pytest
```

Os testes de integração Java configuram H2 em memória. Os testes locais não substituem a verificação de transcrição com áudio real nem a conferência das respostas do Ollama.

## Problemas comuns após clonar

| Sintoma | O que conferir |
| --- | --- |
| STT não inicia | Python 3.12, dependências da `.venv`, modelo `small`, porta 8000 livre e `STT_INTERNAL_API_KEY` no `.env` da API. |
| Modelo Whisper não encontrado | Execute `preparar_modelo.py` com a Python da `.venv`, ou confira `STT_MODEL_PATH`. |
| Triagem usa fallback | Confira `ollama list`, o serviço Ollama e se `OLLAMA_MODEL` corresponde ao modelo instalado. |
| API não conecta ao banco | URL JDBC, usuário, senha, conectividade e SSL do banco hospedado. |
| Cliente não consegue entrar ou abrir chamado | Confira o CNPJ, o vínculo e se SUPORTE ou ADMIN aprovou e manteve ativa a conta. |
| Arquivo existe em uma máquina, mas não em outra | Confira o modo de armazenamento; arquivos locais não são compartilhados apenas pelo banco. |
| Aviso sobre Mailpit ausente | Configure `MAILPIT_PATH` ou inicie um SMTP separado, se quiser testar e-mails. |
| Frontend não alcança a API | Confira `VITE_API_URL`, a porta da API e as origens CORS autorizadas. |
| Foto de perfil não aparece após salvar | Confira se a versão atual do frontend foi publicada, se a API e o túnel estão ativos e se a imagem salva pode ser carregada. O sucesso depende da confirmação do perfil e da imagem pela API. |
| Microfone não funciona pelo IP do celular | A gravação precisa de um contexto seguro. O HTTP local do computador e o acesso por IP no celular têm comportamentos diferentes; use HTTPS com certificado confiável para esse acesso. |

Para testar somente no computador, utilize os endereços `localhost` acima. O comando `npm run dev:rede` expõe o frontend na rede, mas também exige que o celular consiga alcançar a API e que a origem esteja autorizada no CORS. O modo `npm run dev:https` depende dos certificados locais esperados em `cobyte-web/.certs/` e usa a porta 5174.
