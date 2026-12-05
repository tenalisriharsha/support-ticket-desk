package com.supportdesk.backend.service;

import com.supportdesk.backend.domain.EscalationRule;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.exception.ResourceNotFoundException;
import com.supportdesk.backend.repository.EscalationRuleRepository;
import com.supportdesk.backend.web.dto.EscalationRuleDto;
import com.supportdesk.backend.web.dto.EscalationRuleUpdateRequest;
import java.util.Comparator;
import java.util.List;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EscalationRuleService {

    private final EscalationRuleRepository escalationRuleRepository;

    public EscalationRuleService(EscalationRuleRepository escalationRuleRepository) {
        this.escalationRuleRepository = escalationRuleRepository;
    }

    @Transactional(readOnly = true)
    public List<EscalationRuleDto> list() {
        return escalationRuleRepository.findAll().stream()
                .sorted(Comparator.comparing(EscalationRule::getPriority))
                .map(this::toDto)
                .toList();
    }

    public EscalationRuleDto update(TicketPriority priority, EscalationRuleUpdateRequest request) {
        EscalationRule rule = escalationRuleRepository.findByPriority(priority)
                .orElseThrow(() -> new ResourceNotFoundException("No escalation rule for priority " + priority));

        if (rule.getVersion() != request.version()) {
            throw new ObjectOptimisticLockingFailureException(EscalationRule.class, rule.getId());
        }

        rule.setEnabled(request.enabled());
        rule.setRaisePriorityOnBreach(request.raisePriorityOnBreach());
        rule.setReassignToTeamLeadOnBreach(request.reassignToTeamLeadOnBreach());
        rule.setNotifyTeamLeadOnBreach(request.notifyTeamLeadOnBreach());

        return toDto(escalationRuleRepository.saveAndFlush(rule));
    }

    private EscalationRuleDto toDto(EscalationRule rule) {
        return new EscalationRuleDto(
                rule.getId(),
                rule.getPriority(),
                rule.isEnabled(),
                rule.isRaisePriorityOnBreach(),
                rule.isReassignToTeamLeadOnBreach(),
                rule.isNotifyTeamLeadOnBreach(),
                rule.getVersion());
    }
}
