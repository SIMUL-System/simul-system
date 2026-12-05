package com.simulsystem.backend.business.notificacao.email;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prova que o envio por SMTP funciona de verdade: o SmtpEmailGateway, com o
 * JavaMailSender real do Spring, conversa pelo protocolo SMTP com um servidor
 * mínimo aberto neste teste (na própria máquina, numa porta livre) e entrega
 * a mensagem. Nada sai para a internet.
 */
class SmtpEmailGatewayProtocoloTest {

    private ServerSocket servidor;
    private CompletableFuture<List<String>> conversa;
    private final List<String> comandos = Collections.synchronizedList(new ArrayList<>());

    @BeforeEach
    void abrirServidorSmtp() throws IOException {
        servidor = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        conversa = CompletableFuture.supplyAsync(this::atenderUmaConexao);
    }

    @AfterEach
    void fecharServidorSmtp() throws IOException {
        servidor.close();
    }

    @Test
    void deveEntregarOEmailPeloProtocoloSmtp() throws Exception {
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost("127.0.0.1");
        mailSender.setPort(servidor.getLocalPort());
        mailSender.setDefaultEncoding("UTF-8");

        Properties propriedades = mailSender.getJavaMailProperties();
        propriedades.put("mail.smtp.auth", "false");
        propriedades.put("mail.smtp.starttls.enable", "false");
        propriedades.put("mail.smtp.connectiontimeout", "5000");
        propriedades.put("mail.smtp.timeout", "5000");

        SmtpEmailGateway gateway = new SmtpEmailGateway(mailSender, "simul.sistema@gmail.com");

        gateway.enviar("morador@exemplo.com", "SIMUL - Lembrete de coleta", "Coleta amanha no seu bairro.");

        List<String> mensagem = conversa.get(10, TimeUnit.SECONDS);
        String dados = String.join("\n", mensagem);

        assertThat(comandos).anyMatch(c -> c.startsWith("MAIL FROM:<simul.sistema@gmail.com>"));
        assertThat(comandos).anyMatch(c -> c.startsWith("RCPT TO:<morador@exemplo.com>"));
        assertThat(dados)
                .contains("To: morador@exemplo.com")
                .contains("Subject: SIMUL - Lembrete de coleta")
                .contains("Coleta amanha no seu bairro.");
    }

    /** Servidor SMTP mínimo: responde aos comandos e devolve as linhas do DATA. */
    private List<String> atenderUmaConexao() {
        List<String> linhasDoEmail = new ArrayList<>();

        try (Socket cliente = servidor.accept()) {
            cliente.setSoTimeout(10_000);
            BufferedReader entrada = new BufferedReader(
                    new InputStreamReader(cliente.getInputStream(), StandardCharsets.UTF_8));
            OutputStream saida = cliente.getOutputStream();

            responder(saida, "220 simul-teste ESMTP");

            String linha;
            while ((linha = entrada.readLine()) != null) {
                comandos.add(linha);
                String comando = linha.toUpperCase();

                if (comando.startsWith("EHLO") || comando.startsWith("HELO")) {
                    responder(saida, "250 simul-teste");
                } else if (comando.startsWith("DATA")) {
                    responder(saida, "354 Envie a mensagem; termine com .");
                    String linhaDoEmail;
                    while ((linhaDoEmail = entrada.readLine()) != null && !linhaDoEmail.equals(".")) {
                        linhasDoEmail.add(linhaDoEmail);
                    }
                    responder(saida, "250 Mensagem aceita");
                } else if (comando.startsWith("QUIT")) {
                    responder(saida, "221 Ate logo");
                    break;
                } else {
                    responder(saida, "250 OK");
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Falha no servidor SMTP de teste", exception);
        }

        return linhasDoEmail;
    }

    private static void responder(OutputStream saida, String resposta) throws IOException {
        saida.write((resposta + "\r\n").getBytes(StandardCharsets.US_ASCII));
        saida.flush();
    }
}
