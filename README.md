# FIT ALARM

> **Não basta acordar. Você precisa se movimentar!**

Despertador Android que **não tem botão de desligar nem de adiar**. O alarme só para depois que a câmera frontal
confirmar que você fez os exercícios de calistenia, com reconhecimento de pose em tempo real, **100% no aparelho**.

Kotlin · Jetpack Compose · CameraX · MediaPipe Pose Landmarker · Room · AlarmManager · Foreground Service

---

## Status (leia primeiro)

Este projeto foi escrito sem acesso a um Android SDK, a um compilador Kotlin ou a um aparelho. O que foi verificado:

| Verificado | Como |
|---|---|
| Lógica de contagem (flexão, agachamento, polichinelo, abdominal, prancha) | Protótipo Python (`tools/proto_validation.py`) com movimentos sintéticos: 10/10 repetições em 30 sementes por nível de ruído (até 2% da altura da imagem), inclusive em tempos rápidos (flexão 0,8 s, agachamento 1,2 s). Trapaças e formas incorretas (só braços, só pernas, forma rasa, quadril caído, em pé balançando os braços, agachar deitado) contam 0 com ruído realista; no pior caso testado (2%), 3 repetições indevidas em 300 flexões rasas |
| Imports, chaves e referências entre arquivos | Verificação estática por script |
| Testes unitários equivalentes em Kotlin | Escritos em `app/src/test` (**não executados**) |

**Não foi verificado:** compilação, execução em aparelho real, câmera, MediaPipe, desempenho e o comportamento do alarme em cada
fabricante. Espere ajustes pequenos de compilação na primeira sincronização e **calibração dos limiares na sua câmera**
(veja "Calibrar o reconhecimento"). Faça a lista de "Primeiro teste" abaixo antes de confiar o seu despertar a ele.

---

## Gerar o APK

O APK **não vem pronto no zip**: ele precisa ser compilado com o Android SDK. Há dois caminhos.

**A) Sem instalar nada (GitHub Actions)**
1. Crie um repositório no GitHub (pode ser privado) e envie o conteúdo da pasta `FitAlarm` (inclui `.github/workflows/build-apk.yml`).
2. Abra a aba **Actions > Build APK > Run workflow**. Leva alguns minutos.
3. Ao terminar, baixe o artefato **FitAlarm-debug-apk** (um zip com `app-debug.apk`).
4. No celular: copie o APK, toque nele e permita "Instalar apps desconhecidos" para o gerenciador de arquivos/navegador.

> A pasta `.github` é oculta em alguns sistemas (macOS/Linux) e pode ficar de fora do upload. Se a aba Actions não mostrar o workflow **Build APK**,
> no GitHub use **Add file > Create new file**, digite o nome `.github/workflows/build-apk.yml` e cole o conteúdo de `tools/build-apk.yml`.
> O build começa sozinho a cada envio (e também manualmente em Run workflow).
> Se o build falhar, abra a execução com ❌, expanda o passo "Gerar APK (debug)" e copie as linhas que começam com `e:` (erros do Kotlin) para me enviar.

**B) Android Studio**: abra a pasta, aguarde o sync e use **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
O arquivo sai em `app/build/outputs/apk/debug/app-debug.apk`. Pelo terminal: `gradle assembleDebug`.

O APK de debug é assinado com a chave de debug (basta para instalar e testar). Para distribuir, gere um `release` assinado com sua chave.
Se o build falhar, o log mostra o erro; envie-o para corrigir.

---

## Como compilar

1. Android Studio **Ladybug (2024.2.1)** ou mais novo, JDK 17.
2. `File > Open` na pasta `FitAlarm` e aguarde o sync do Gradle (o wrapper aponta para Gradle 8.9).
   - Sem o script `gradlew`? Com o Gradle 8.9 instalado: `gradle wrapper --gradle-version 8.9`.
3. O modelo de pose (~5 MB, `pose_landmarker_lite.task`) é **baixado automaticamente** pela tarefa `downloadPoseModel`
   durante o build. Sem internet, baixe manualmente e salve em `app/src/main/assets/`:
   `https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task`
4. Rode em um **aparelho físico** (emulador não serve para testar a câmera com o corpo). minSdk 26, targetSdk 35.
5. Mais precisão, menos velocidade: `./gradlew assembleDebug -PposeModel=full` (o app usa o mais preciso que achar em assets).

Testes unitários: `./gradlew testDebugUnitTest`.

---

## Primeiro teste (nesta ordem)

1. Abra o app e conceda **câmera** e **notificações**. Abra **Saúde do alarme** (ícone de escudo) e resolva os itens vermelhos.
2. Toque no ícone de halter (**Testar exercícios**) e faça cada exercício. Ache o melhor lugar para o celular
   (cada exercício mostra a dica de posicionamento).
3. Crie um alarme para **daqui a 2 minutos**, bloqueie a tela e espere. Confira: toca, a tela acende sobre o bloqueio,
   não há como parar sem os exercícios, o som segue durante os exercícios e para só no fim.
4. Repita com o app fechado, depois com o celular reiniciado.
5. Teste a **alternativa segura**: negue a câmera ou cubra a lente por 60 s.
6. Teste "Testar agora" no editor de um alarme salvo para repetir o fluxo sem esperar.

---

## Fluxo do alarme

```
AlarmManager.setAlarmClock ──► AlarmReceiver ──► AlarmService (foreground, mediaPlayback)
                                                   ├─ toca no stream de ALARME (volume e rampa por intensidade) + vibração
                                                   ├─ notificação contínua sem botão de parar, com full-screen intent
                                                   └─ vigia: se a tela sair da frente, reabre/renotifica a cada 12 s
RingActivity (sobre a tela de bloqueio) ► "ABRIR CÂMERA" ► reconhece a posição ► conta ► valida
   └─ só então grava o histórico e chama AlarmService.stop()
```

- Reinício do aparelho, mudança de hora/fuso e atualização do app reagendam tudo (`BootReceiver`).
- O serviço restaurado pelo sistema retoma o toque (estado em `RingPrefs`).
- Abrir o app com o alarme tocando leva direto ao desafio; não existe "desligar" dentro do app.
- **Trava de segurança:** depois de 60 minutos o alarme é silenciado e registrado como "não concluído"
  (`AlarmService.MAX_RING_MS`), para não tocar horas num aparelho abandonado.

### O que o Android não deixa um app impedir
O usuário ainda pode desligar o aparelho, forçar a parada do app ou tirar o volume do sistema. Além disso, **depois de um reinício os alarmes só são reagendados no primeiro desbloqueio** (o banco fica em armazenamento protegido por senha; suporte a Direct Boot não foi implementado), então desbloqueie o aparelho após reiniciar. O app reduz esses riscos
(stream de alarme, volume restaurado só no fim, reabertura da tela) mas não pode eliminá-los. Em Xiaomi, Huawei, Oppo,
Vivo e algumas Samsung é preciso liberar "início automático"/"sem restrições de bateria" (a tela **Saúde do alarme** explica).

---

## Reconhecimento dos exercícios

Pontos do corpo: 33 landmarks do MediaPipe, suavizados (média exponencial) e analisados por máquinas de estado em
`pose/Trackers.kt`. Cada exercício tem duas fases: **reconhecer a posição inicial** (mantida por ~0,5–0,8 s) e **contar**.

| Exercício | Posição de câmera | Conta quando |
|---|---|---|
| Flexão | de lado, no chão | corpo horizontal e alinhado; cotovelo desce a ≤ 100° (e permanece ≥ 200 ms) e volta a ≥ 150°; quadril não cai |
| Agachamento | de frente ou de lado | **os dois** joelhos (ângulo 3D) ≤ 112° por ≥ 200 ms e voltam a ≥ 155°; tronco ereto (< 70° da vertical) |
| Polichinelo | de frente | braços **e** pernas abrem juntos (pulsos acima do nariz, pés ≥ 1,5× a largura dos ombros) e fecham juntos |
| Abdominal | de lado, deitado | tronco sai de < 25°, passa de 60° por ≥ 150 ms e volta a < 28° da horizontal |
| Prancha | de lado, no chão | corpo horizontal e reto (≥ 150°); o cronômetro **pausa** se o quadril cair/subir |

Contra trapaça: exige corpo inteiro visível, orientação do corpo (horizontal/vertical), movimento coordenado entre
membros e profundidade mantida por tempo mínimo (evita contar um quadro ruidoso). Movimento incorreto não conta e gera
orientação em tempo real ("Desça mais!", "Mantenha o corpo reto", "Suba o quadril") e o esqueleto fica âmbar.

**Dificuldade:** Fácil 5, Médio 10, Difícil 20 repetições por exercício (prancha: 15 / 30 / 60 s) ou **Personalizado**
(mistura exercícios e define repetições/segundos de cada um).

### Calibrar o reconhecimento
Todos os limiares estão nomeados em `Trackers.kt` (ângulos 100°/130°/150°, 112°/140°/155°, razões de braços e pés…).
Se contar de menos, relaxe o limiar de profundidade em 5–10°; se contar de mais, aumente `MIN_DEPTH_MS`. Reproduza o
caso em `TrackerTest.kt`/`tools/proto_validation.py` antes de mexer.

### Alternativa segura
Se a permissão da câmera for negada, não houver câmera, o modelo falhar, a câmera parar de enviar imagens por 12 s ou a
posição não for reconhecida por 60 s, aparece **"Usar desafio alternativo"**: resolver 3/5/8 contas (conforme a dificuldade)
desliga o alarme e a sessão fica marcada como "alternativa" no histórico. Pode ser desativada por alarme.

---

## Privacidade
- O app **não declara a permissão INTERNET**: as imagens não têm como sair do aparelho.
- Os quadros da câmera existem só em memória durante a análise; nada de foto/vídeo é gravado.
- Histórico e alarmes ficam em um banco Room local (`allowBackup=false`: sem cópia na nuvem).
- O modelo é baixado **no build**, não em tempo de execução.

---

## Estrutura

```
app/src/main/java/com/fitalarm/app/
├─ alarm/   AlarmScheduler, AlarmReceiver, BootReceiver, AlarmService, AlarmSoundPlayer, Notifier, RingState
├─ data/    Room (alarmes, sessões, logs), FitRepository, RingPrefs
├─ domain/  Exercise, Difficulty, Challenge, AlarmTime, Days, ToneCatalog
├─ pose/    PoseFrame/Geo/Smoother, Trackers (5 exercícios), WorkoutEngine, PoseLandmarkerHelper, Feedback
├─ ui/      home, editor (alarme, exercícios, dificuldade), ring (alarme + câmera + treino), history, health, theme
└─ util/    Permissions (estado de confiabilidade, atalhos de configurações)
```

Telas: início com relógio e próximo alarme · criar/editar alarme · seleção de exercícios · dificuldade · alarme ativado ·
reconhecimento corporal · execução com contador · conclusão motivacional · histórico e estatísticas · saúde do alarme.

## Para publicar na Play Store
`USE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` e `SYSTEM_ALERT_WINDOW` exigem justificativa de política (app de despertador);
`SYSTEM_ALERT_WINDOW` é opcional aqui e pode ser removida (a reabertura da tela passa a depender só da notificação).
Ative o R8 em `release` com as regras do MediaPipe já presentes em `proguard-rules.pro`.
