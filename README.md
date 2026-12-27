# TCL APK Installer — build na nuvem

Este pacote contém:
- `TCLAPKReceiver/`: projeto Android (Java) do aplicativo receptor para Android TV.
- `Chrome-Extension/`: extensão Manifest V3 para enviar APKs ao receptor pela rede local.
- `.github/workflows/build-apk.yml`: workflow para compilar o APK na nuvem pelo GitHub Actions, sem instalar Android Studio, Java, Gradle, Python ou ADB no computador.

## Gerar o APK sem Android Studio

Você precisará de uma conta GitHub (gratuita) e internet.

1. Entre em https://github.com e crie uma conta, se ainda não tiver.
2. Clique em **New repository**. Dê um nome como `tcl-apk-installer`. Pode deixar **Private**.
3. Crie o repositório.
4. Na página do repositório, use **Add file > Upload files**.
5. Extraia este ZIP no computador. Envie o conteúdo da pasta `TCL-APK-Installer` (incluindo a pasta oculta `.github`, `TCLAPKReceiver` e `Chrome-Extension`) para o repositório. Se a pasta `.github` não aparecer no seletor, ative a exibição de arquivos ocultos ou envie-a separadamente.
6. Clique em **Commit changes**.
7. Abra a aba **Actions**. Selecione **Build TCL APK Receiver**.
8. Clique em **Run workflow** e confirme.
9. Aguarde o trabalho terminar com marca verde.
10. Abra a execução concluída. Na seção **Artifacts**, baixe `TCL-APK-Receiver-debug`.
11. Extraia o arquivo baixado. Dentro dele estará `app-debug.apk`.
12. Copie `app-debug.apk` para um pendrive e instale na TV.

O workflow usa Java 17, Gradle 8.2.1 e Android SDK no executor hospedado pelo GitHub. O APK gerado é de depuração, suficiente para instalação manual e testes. A instalação na TV ainda exige confirmação do Android.

## Como usar depois de instalado

1. Abra TCL APK Receiver na TV e mantenha-o aberto durante o envio.
2. O app mostra um endereço local na porta 8765.
3. Carregue `Chrome-Extension` em `chrome://extensions` > Modo do desenvolvedor > Carregar sem compactação.
4. Informe o endereço mostrado na TV, teste a conexão e selecione um APK.
5. Envie o arquivo. Na TV, autorize instalação de apps desconhecidos para TCL APK Receiver, se solicitado, e confirme.

## Segurança e limitações

- O receptor aceita uploads enquanto o aplicativo está aberto.
- O envio usa HTTP na rede local, sem criptografia. Use apenas em rede Wi-Fi confiável.
- Não há instalação silenciosa: o Android sempre apresenta confirmação.
- O receptor não contorna bloqueios de compatibilidade, arquitetura ou assinatura.
- O APK é fonte de depuração; não é uma versão publicada na Play Store.


## Gerenciador de aplicativos (v1.1)
A extensão agora oferece uma lista de apps que possuem atividade de inicialização (Launcher), com ações para abrir e solicitar desinstalação. A desinstalação sempre abre a confirmação do Android na TV; não é silenciosa. O app receptor precisa ser recompilado e reinstalado com esta versão para disponibilizar `/apps`, `/launch` e `/uninstall`.

### Atualizar pelo GitHub
Envie/substitua os arquivos atualizados de `TCLAPKReceiver` e `Chrome-Extension` no repositório, incluindo `app/build.gradle`. O workflow existente compilará o novo APK. Baixe o novo artefato e instale-o na TV por cima da versão anterior (mesmo applicationId e assinatura de debug gerada pelo mesmo workflow; mantenha a mesma chave/ambiente de compilação para permitir atualização). Atualize a extensão em `chrome://extensions` usando **Recarregar** e a pasta `Chrome-Extension` atualizada.

### Observações
- A lista mostra apps que têm atividade de inicialização; componentes internos sem ícone de launcher não aparecem.
- O Android pode impedir a abertura de alguns apps por restrições próprias.
- O servidor é HTTP sem autenticação, pensado apenas para rede doméstica confiável. Não exponha a porta 8765 à internet.


## Novidades da versão 1.2
- Ícone próprio do TCL APK Receiver no launcher da TV.
- Página de envio adaptada para celular: conecte o telefone à mesma rede Wi-Fi, abra no navegador `http://IP-DA-TV:8765`, escolha um APK e toque em Enviar APK para a TV.
- O envio móvel usa o mesmo receptor; não é necessário instalar outro aplicativo no celular.
- A instalação do APK continua exigindo confirmação na televisão.
