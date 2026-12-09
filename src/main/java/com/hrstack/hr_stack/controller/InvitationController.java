package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.AcceptInvitationRequest;
import com.hrstack.hr_stack.dto.InvitationValidateResponse;
import com.hrstack.hr_stack.service.InvitationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;


@RestController
@RequestMapping("/invitation")
@Tag(name = "Invitation")
public class InvitationController {

    private final InvitationService invitationService;

    public InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @GetMapping("/validate")
    public ResponseEntity<InvitationValidateResponse> validate(
            @RequestParam String token) {

        return ResponseEntity.ok(invitationService.validate(token));
    }

    @PostMapping("/accept")
    public ResponseEntity<Map<String, String>> accept(
            @Valid @RequestBody AcceptInvitationRequest request) {

        invitationService.accept(request);
        return ResponseEntity.ok(Map.of("message", "Password set. You can now log in."));
    }
}