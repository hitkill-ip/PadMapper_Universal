# PadMapper Universal

Remapeador de controles USB/Bluetooth genéricos para o padrão Xbox, **sem root**.

- Detecta qualquer controle (SOURCE_GAMEPAD / SOURCE_JOYSTICK) e mostra nome + VID/PID.
- Tela de teste estilo "Gamepad Tester" mostra o código de cada botão e eixo.
- Mapeamento estilo PPSSPP, 2 bindings por ação, perfis editáveis, exportar/importar em JSON.
- Serviço em segundo plano via **Shizuku** (sem overlay, só uma notificação).

## Como usar
1. Instale e inicie o Shizuku (depuração sem fio).
2. Abra o PadMapper, escolha um perfil e toque em **Ativar**.
3. Se os botões do seu controle forem diferentes, use **Testar controle** e **Editar mapeamento**.
4. Opcional: ative o serviço de Acessibilidade para evitar botão duplicado.

## Limitações
Sem root não é possível criar um dispositivo Xbox virtual (/dev/uinput). O app injeta eventos
Xbox no sistema; o jogo continua vendo o controle físico original por baixo. Alguns jogos
ignoram eventos injetados.
