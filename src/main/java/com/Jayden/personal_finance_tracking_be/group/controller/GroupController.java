package com.Jayden.personal_finance_tracking_be.group.controller;

import com.Jayden.personal_finance_tracking_be.group.dto.CreateGroupRequest;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupMemberResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSettlementResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSplitResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSummaryResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.JoinGroupRequest;
import com.Jayden.personal_finance_tracking_be.group.dto.SettleSplitRequest;
import com.Jayden.personal_finance_tracking_be.group.dto.UpdateGroupRequest;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import com.Jayden.personal_finance_tracking_be.group.service.GroupService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/groups")
@RequiredArgsConstructor
public class GroupController {

    private final GroupService groupService;

    @GetMapping
    public ResponseEntity<List<GroupResponse>> listGroups(
            @RequestParam(required = false) GroupMode mode,
            @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return ResponseEntity.ok(groupService.listGroups(SecurityUtils.currentUserId(), mode, includeArchived));
    }

    @PostMapping
    public ResponseEntity<GroupResponse> createGroup(@Valid @RequestBody CreateGroupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(groupService.createGroup(SecurityUtils.currentUserId(), request));
    }

    @PostMapping("/join")
    public ResponseEntity<GroupResponse> joinGroup(@Valid @RequestBody JoinGroupRequest request) {
        return ResponseEntity.ok(groupService.joinGroup(SecurityUtils.currentUserId(), request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<GroupResponse> getGroup(@PathVariable UUID id) {
        return ResponseEntity.ok(groupService.getGroup(SecurityUtils.currentUserId(), id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<GroupResponse> updateGroup(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateGroupRequest request
    ) {
        return ResponseEntity.ok(groupService.updateGroup(SecurityUtils.currentUserId(), id, request));
    }

    @PostMapping("/{id}/regenerate-invite-code")
    public ResponseEntity<GroupResponse> regenerateInviteCode(@PathVariable UUID id) {
        return ResponseEntity.ok(groupService.regenerateInviteCode(SecurityUtils.currentUserId(), id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteGroup(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean archive
    ) {
        groupService.deleteGroup(SecurityUtils.currentUserId(), id, archive);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/summary")
    public ResponseEntity<GroupSummaryResponse> getGroupSummary(@PathVariable UUID id) {
        return ResponseEntity.ok(groupService.getSummary(SecurityUtils.currentUserId(), id));
    }

    @GetMapping("/{id}/members")
    public ResponseEntity<List<GroupMemberResponse>> listGroupMembers(@PathVariable UUID id) {
        return ResponseEntity.ok(groupService.listMembers(SecurityUtils.currentUserId(), id));
    }

    @DeleteMapping("/{id}/members/{userId}")
    public ResponseEntity<Void> removeOrLeaveMember(
            @PathVariable UUID id,
            @PathVariable UUID userId
    ) {
        groupService.removeOrLeaveMember(SecurityUtils.currentUserId(), id, userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/settlements")
    public ResponseEntity<GroupSettlementResponse> getGroupSettlements(@PathVariable UUID id) {
        return ResponseEntity.ok(groupService.getSettlements(SecurityUtils.currentUserId(), id));
    }

    @PatchMapping("/{id}/splits/{splitId}/settle")
    public ResponseEntity<GroupSplitResponse> settleSplit(
            @PathVariable UUID id,
            @PathVariable UUID splitId,
            @Valid @RequestBody SettleSplitRequest request
    ) {
        return ResponseEntity.ok(
                groupService.settleSplit(SecurityUtils.currentUserId(), id, splitId, request)
        );
    }
}
