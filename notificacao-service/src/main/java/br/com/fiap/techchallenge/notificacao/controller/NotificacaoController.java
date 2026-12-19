package br.com.fiap.techchallenge.notificacao.controller;

import br.com.fiap.techchallenge.notificacao.dto.NotificacaoResponse;
import br.com.fiap.techchallenge.notificacao.repository.NotificacaoRepository;
import br.com.fiap.techchallenge.notificacao.security.ResourceServerConfig;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/notificacoes")
public class NotificacaoController {

    private final NotificacaoRepository repository;

    public NotificacaoController(NotificacaoRepository repository) {
        this.repository = repository;
    }

    /**
     * Notificações do usuário autenticado (avisos e lembretes), da mais recente para a mais antiga.
     *
     * <p>O id vem do próprio token (claim {@code usuarioId}), nunca de um parâmetro da requisição:
     * assim um paciente não consegue ver as notificações de outro.
     */
    @GetMapping("/minhas")
    @Transactional(readOnly = true)
    public List<NotificacaoResponse> minhas(@AuthenticationPrincipal Jwt jwt) {
        Object usuarioId = jwt.getClaim(ResourceServerConfig.CLAIM_USUARIO_ID);
        if (!(usuarioId instanceof Number id)) {
            throw new AccessDeniedException("Token sem o identificador do usuário");
        }
        return repository.findByPacienteIdOrderByEnviadaEmDesc(id.longValue()).stream()
                .map(NotificacaoResponse::de)
                .toList();
    }
}
