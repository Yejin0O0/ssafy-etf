package com.ssafy.etf.global.exception;

import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.net.URI;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import jakarta.validation.ConstraintViolation;

/**
 * 모든 오류를 RFC 9457 Problem Details + {@code code}, {@code errors}로 바꾼다 (API 규약 6·7절, ADR 0012).
 * Spring MVC 표준 예외는 {@link ResponseEntityExceptionHandler}가 상태 코드를 정하고, 여기서 {@code code}와 {@code errors}를 붙인다.
 * 인증·인가 오류(401, 403)는 Spring Security 설정에서 따로 처리한다 (BE 컨벤션 6절).
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	static final String CODE = "code";
	static final String ERRORS = BusinessException.ERRORS;
	public static final String INTERNAL_ERROR_DETAIL = "서버 오류가 발생했습니다.";
	private static final URI BLANK_TYPE = URI.create("about:blank");

	private static final Set<String> REQUIRED_CONSTRAINTS = Set.of("NotNull", "NotBlank", "NotEmpty");
	private static final Set<String> LENGTH_CONSTRAINTS = Set.of("Size", "Length", "MaxCodePoints");
	private static final Set<String> RANGE_CONSTRAINTS = Set.of("Min", "Max", "DecimalMin", "DecimalMax", "Positive",
		"PositiveOrZero", "Negative", "NegativeOrZero", "Range", "Digits");

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<Object> handleBusinessException(BusinessException ex, WebRequest request) {
		ErrorCode errorCode = ex.getErrorCode();
		ProblemDetail body = problem(errorCode.status(), ex.getMessage(), errorCode, List.of());
		ex.getProperties().forEach(body::setProperty);
		HttpHeaders headers = new HttpHeaders();
		Object retryAfter = ex.getProperties().get(BusinessException.RETRY_AFTER_SECONDS);
		if (retryAfter != null) {
			headers.set(HttpHeaders.RETRY_AFTER, retryAfter.toString());
		}
		return handleExceptionInternal(ex, body, headers, errorCode.status(), request);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
		log.error("예상하지 못한 서버 오류", ex);
		HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
		ProblemDetail body = problem(status, INTERNAL_ERROR_DETAIL, CommonErrorCode.INTERNAL_ERROR, List.of());
		return handleExceptionInternal(ex, body, new HttpHeaders(), status, request);
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
		HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldErrorResponse> errors = ex.getBindingResult().getFieldErrors().stream()
			.map(GlobalExceptionHandler::toFieldError)
			.toList();
		return invalidInput(ex, errors, headers, request);
	}

	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
		HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldErrorResponse> errors = ex.getParameterValidationResults().stream()
			.flatMap(result -> result.getResolvableErrors().stream()
				.map(error -> {
					String field = result.getMethodParameter().getParameterName();
					ConstraintViolation<?> violation = result.unwrap(error, ConstraintViolation.class);
					return new FieldErrorResponse(field, fieldCode(violation), error.getDefaultMessage());
				}))
			.toList();
		return invalidInput(ex, errors, headers, request);
	}

	@Override
	protected ResponseEntity<Object> handleMissingServletRequestParameter(MissingServletRequestParameterException ex,
		HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldErrorResponse> errors = List.of(
			new FieldErrorResponse(ex.getParameterName(), "REQUIRED", "필수 파라미터가 없습니다."));
		return invalidInput(ex, errors, headers, request);
	}

	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
		HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "요청 본문을 읽을 수 없습니다.",
			CommonErrorCode.MALFORMED_REQUEST, List.of());
		return handleExceptionInternal(ex, body, headers, HttpStatus.BAD_REQUEST, request);
	}

	@Override
	protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
		HttpStatusCode status, WebRequest request) {
		ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "파라미터 타입이 맞지 않습니다: " + ex.getPropertyName(),
			CommonErrorCode.MALFORMED_REQUEST, List.of());
		return handleExceptionInternal(ex, body, headers, HttpStatus.BAD_REQUEST, request);
	}

	/**
	 * 모든 오류 응답이 지나는 곳. {@code code}와 {@code errors}가 없으면 상태 코드로 채운다.
	 */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
		HttpStatusCode statusCode, WebRequest request) {
		ProblemDetail problem = body instanceof ProblemDetail detail ? detail : ProblemDetail.forStatus(statusCode);
		// 기본값이라 직렬화에서 빠지므로 명시한다. 응답에 항상 "type": "about:blank"를 둔다 (API 규약 6절)
		problem.setType(BLANK_TYPE);
		Map<String, Object> properties = problem.getProperties();
		if (properties == null || !properties.containsKey(CODE)) {
			problem.setProperty(CODE, codeFor(statusCode).name());
		}
		if (properties == null || !properties.containsKey(ERRORS)) {
			problem.setProperty(ERRORS, List.of());
		}
		if (statusCode.is5xxServerError()) {
			// 내부 정보를 응답에 담지 않는다 (API 규약 6절)
			problem.setDetail(INTERNAL_ERROR_DETAIL);
		}
		return super.handleExceptionInternal(ex, problem, headers, statusCode, request);
	}

	private ResponseEntity<Object> invalidInput(Exception ex, List<FieldErrorResponse> errors, HttpHeaders headers,
		WebRequest request) {
		ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "요청한 값이 올바르지 않습니다.", CommonErrorCode.INVALID_INPUT,
			errors);
		return handleExceptionInternal(ex, body, headers, HttpStatus.BAD_REQUEST, request);
	}

	private static ProblemDetail problem(HttpStatusCode status, String detail, ErrorCode code,
		List<FieldErrorResponse> errors) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty(CODE, code.name());
		problem.setProperty(ERRORS, errors);
		return problem;
	}

	private static ErrorCode codeFor(HttpStatusCode status) {
		return switch (status.value()) {
			case 401 -> CommonErrorCode.UNAUTHORIZED;
			case 403 -> CommonErrorCode.FORBIDDEN;
			case 404 -> CommonErrorCode.RESOURCE_NOT_FOUND;
			case 405 -> CommonErrorCode.METHOD_NOT_ALLOWED;
			case 429 -> CommonErrorCode.TOO_MANY_REQUESTS;
			default -> status.is4xxClientError() ? CommonErrorCode.MALFORMED_REQUEST : CommonErrorCode.INTERNAL_ERROR;
		};
	}

	private static FieldErrorResponse toFieldError(FieldError error) {
		ConstraintViolation<?> violation = error.contains(ConstraintViolation.class)
			? error.unwrap(ConstraintViolation.class)
			: null;
		return new FieldErrorResponse(error.getField(), fieldCode(violation), error.getDefaultMessage());
	}

	/**
	 * 검증 어노테이션을 필드 검증 오류 코드로 바꾼다 (API 규약 7절). 입력값은 길이 판단에만 쓰고 응답에 담지 않는다.
	 */
	static String fieldCode(ConstraintViolation<?> violation) {
		if (violation == null) {
			return "INVALID_FORMAT";
		}
		Annotation annotation = violation.getConstraintDescriptor().getAnnotation();
		String constraint = annotation.annotationType().getSimpleName();
		if (REQUIRED_CONSTRAINTS.contains(constraint)) {
			return "REQUIRED";
		}
		if (LENGTH_CONSTRAINTS.contains(constraint)) {
			Object min = violation.getConstraintDescriptor().getAttributes().get("min");
			int length = lengthOf(violation.getInvalidValue());
			return min instanceof Integer minLength && length < minLength ? "TOO_SHORT" : "TOO_LONG";
		}
		if (RANGE_CONSTRAINTS.contains(constraint)) {
			return "OUT_OF_RANGE";
		}
		return "INVALID_FORMAT";
	}

	private static int lengthOf(Object value) {
		return switch (value) {
			case null -> 0;
			case CharSequence text -> text.length();
			case Collection<?> collection -> collection.size();
			case Map<?, ?> map -> map.size();
			default -> value.getClass().isArray() ? Array.getLength(value) : 0;
		};
	}
}
