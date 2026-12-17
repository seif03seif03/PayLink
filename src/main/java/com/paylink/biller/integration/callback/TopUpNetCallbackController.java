package com.paylink.biller.integration.callback;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/callbacks/topupnet")
public class TopUpNetCallbackController {

	private final TopUpNetCallbackService callbackService;

	public TopUpNetCallbackController(TopUpNetCallbackService callbackService) {
		this.callbackService = callbackService;
	}

	@PostMapping
	public ResponseEntity<CallbackAcceptance> receive(
			@Valid @RequestBody TopUpNetCallbackRequest request,
			@RequestHeader("X-TopUpNet-Signature") String signature) {
		CallbackAcceptance acceptance = callbackService.accept(request, signature);
		if (!acceptance.paymentReferenceFound()) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.status(
				acceptance.duplicate() ? HttpStatus.OK : HttpStatus.ACCEPTED)
				.body(acceptance);
	}
}
