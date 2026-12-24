package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.api.dto.DomainErrorCode;
import io.github.vndmtrx.frota.api.dto.ProblemDetailResponse;
import io.github.vndmtrx.frota.api.dto.ProblemDetailResponse.ViolationDto;
import io.github.vndmtrx.frota.application.CondutorBloqueadoApiException;
import io.github.vndmtrx.frota.application.ResourceNotFoundException;
import io.github.vndmtrx.frota.domain.OperacaoBloqueadaException;
import io.github.vndmtrx.frota.security.AuthException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

@RestControllerAdvice
public class ProblemDetailExceptionHandler {

	private static final String ERROR_TYPE_BASE = "https://api.a-que-ponto-chegamos.local/errors/";

	@ExceptionHandler(AuthException.class)
	public ResponseEntity<ProblemDetailResponse> handleAuth(AuthException ex, HttpServletRequest request) {
		String title = switch (ex.getErrorCode()) {
			case LDAP_INDISPONIVEL -> "Diretório corporativo indisponível";
			case REFRESH_TOKEN_REUSE_DETECTED -> "Reutilização de token detectada";
			case TOKEN_EXPIRADO -> "Token expirado";
			default -> "Credenciais inválidas";
		};
		return build(ex.getHttpStatus(), ex.getErrorCode(), title, ex.getMessage(), request, null);
	}

	@ExceptionHandler(ResourceNotFoundException.class)
	public ResponseEntity<ProblemDetailResponse> handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
		String title = ex.getErrorCode() == DomainErrorCode.VEICULO_NAO_ENCONTRADO
				? "Veículo não encontrado"
				: "Recurso não encontrado";
		return build(HttpStatus.NOT_FOUND.value(), ex.getErrorCode(), title, ex.getMessage(), request, null);
	}

	@ExceptionHandler(CondutorBloqueadoApiException.class)
	public ResponseEntity<ProblemDetailResponse> handleCondutorBloqueado(CondutorBloqueadoApiException ex, HttpServletRequest request) {
		String title = ex.getErrorCode() == DomainErrorCode.CNH_EXPIRADA
				? "CNH do condutor expirada"
				: "Condutor desabilitado";
		return build(422, ex.getErrorCode(), title, ex.getMessage(), request, null);
	}

	@ExceptionHandler(OperacaoBloqueadaException.class)
	public ResponseEntity<ProblemDetailResponse> handleOperacaoBloqueada(OperacaoBloqueadaException ex, HttpServletRequest request) {
		return switch (ex.getErrorCode()) {
			case CNH_EXPIRADA -> build(
					422,
					DomainErrorCode.CNH_EXPIRADA,
					"CNH do condutor expirada",
					"Não foi possível liberar a saída porque a CNH do condutor consta como expirada no cadastro. O perfil foi desabilitado temporariamente; procure o Setor de Gestão da Frota para atualizar a habilitação.",
					request,
					null
			);
			case CONDUTOR_INATIVO -> build(
					422,
					DomainErrorCode.VALIDACAO_ENTRADA,
					"Condutor desabilitado",
					"Não foi possível liberar a saída porque o condutor consta como desabilitado no cadastro. Procure o Setor de Gestão da Frota para regularização.",
					request,
					null
			);
			case CHEGADA_SEM_VIAGEM_ABERTA -> build(
					422,
					DomainErrorCode.CHEGADA_SEM_VIAGEM_ABERTA,
					"Nenhuma viagem em aberto para este veículo",
					"Não há viagem em aberto registrada para este veículo neste momento. Por segurança e integridade do livro de bordo, a chegada não pôde ser concluída. Entre em contato com o Setor de Gestão da Frota para eventual registro retroativo.",
					request,
					null
			);
			case VEICULO_INATIVO -> build(
					422,
					DomainErrorCode.VEICULO_INATIVO,
					"Veículo fora de operação",
					"Este veículo está temporariamente fora de operação no cadastro e não aceita novos lançamentos. Consulte o Setor de Gestão da Frota para mais informações.",
					request,
					null
			);
			case IDEMPOTENCY_CONFLICT -> build(
					HttpStatus.CONFLICT.value(),
					DomainErrorCode.IDEMPOTENCY_CONFLICT,
					"Conflito de idempotência",
					"Esta chave de idempotência já foi utilizada anteriormente com conteúdo diferente. Abra uma nova confirmação caso deseje registrar um novo lançamento.",
					request,
					null
			);
			case RETIFICACAO_NAO_AUTORIZADA -> build(
					HttpStatus.FORBIDDEN.value(),
					DomainErrorCode.RETIFICACAO_NAO_AUTORIZADA,
					"Operação restrita ao Setor de Gestão da Frota",
					"Apenas o Setor de Gestão da Frota pode emitir retificações no livro de bordo.",
					request,
					null
			);
			case EVENTO_REFERENCIADO_INEXISTENTE -> build(
					HttpStatus.NOT_FOUND.value(),
					DomainErrorCode.VALIDACAO_ENTRADA,
					"Evento referenciado não encontrado",
					"O evento referenciado não foi localizado no livro de bordo. Verifique o identificador junto ao Setor de Gestão da Frota.",
					request,
					null
			);
		};
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ProblemDetailResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
		return build(
				HttpStatus.FORBIDDEN.value(),
				DomainErrorCode.RETIFICACAO_NAO_AUTORIZADA,
				"Acesso restrito ao Setor de Gestão da Frota",
				"Apenas o Setor de Gestão da Frota possui permissão para esta operação.",
				request,
				null
		);
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ProblemDetailResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
		List<ViolationDto> violations = ex.getBindingResult().getFieldErrors().stream()
				.map(fe -> new ViolationDto(fe.getField(), fe.getDefaultMessage()))
				.toList();
		return build(
				422,
				DomainErrorCode.VALIDACAO_ENTRADA,
				"Dados de entrada inválidos",
				"Verifique os campos informados antes de confirmar o lançamento.",
				request,
				violations
		);
	}

	@ExceptionHandler(MissingRequestHeaderException.class)
	public ResponseEntity<ProblemDetailResponse> handleMissingHeader(MissingRequestHeaderException ex, HttpServletRequest request) {
		return build(
				422,
				DomainErrorCode.VALIDACAO_ENTRADA,
				"Cabeçalho obrigatório ausente",
				"O cabeçalho obrigatório '" + ex.getHeaderName() + "' não foi informado.",
				request,
				List.of(new ViolationDto(ex.getHeaderName(), "Cabeçalho obrigatório"))
		);
	}

	@ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
	public ResponseEntity<ProblemDetailResponse> handleBadInput(Exception ex, HttpServletRequest request) {
		String detail = ex instanceof IllegalArgumentException
				? ex.getMessage()
				: "Não foi possível interpretar os dados enviados. Revise os valores informados.";
		return build(
				422,
				DomainErrorCode.VALIDACAO_ENTRADA,
				"Dados de entrada inválidos",
				detail,
				request,
				null
		);
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ProblemDetailResponse> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
		String msg = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage().toLowerCase() : "";
		if (msg.contains("idempotency")) {
			return build(
					HttpStatus.CONFLICT.value(),
					DomainErrorCode.IDEMPOTENCY_CONFLICT,
					"Conflito de idempotência",
					"Esta chave de idempotência já está em processamento ou foi utilizada com outro conteúdo.",
					request,
					null
			);
		}
		return build(
				422,
				DomainErrorCode.VALIDACAO_ENTRADA,
				"Registro duplicado",
				"Já existe um cadastro com o identificador único informado (placa ou matrícula). Consulte o Setor de Gestão da Frota.",
				request,
				null
		);
	}

	private ResponseEntity<ProblemDetailResponse> build(
			int status,
			DomainErrorCode errorCode,
			String title,
			String detail,
			HttpServletRequest request,
			List<ViolationDto> violations
	) {
		ProblemDetailResponse body = new ProblemDetailResponse(
				ERROR_TYPE_BASE + errorCode.name().toLowerCase().replace('_', '-'),
				title,
				status,
				detail,
				request.getRequestURI(),
				errorCode,
				violations
		);
		return ResponseEntity.status(status)
				.contentType(MediaType.APPLICATION_PROBLEM_JSON)
				.body(body);
	}
}
