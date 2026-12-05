package com.supportdesk.backend.service;

import com.supportdesk.backend.domain.SlaPolicy;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.exception.ResourceNotFoundException;
import com.supportdesk.backend.repository.SlaPolicyRepository;
import com.supportdesk.backend.web.dto.SlaPolicyDto;
import com.supportdesk.backend.web.dto.SlaPolicyUpdateRequest;
import java.util.Comparator;
import java.util.List;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SlaPolicyService {

    private final SlaPolicyRepository slaPolicyRepository;

    public SlaPolicyService(SlaPolicyRepository slaPolicyRepository) {
        this.slaPolicyRepository = slaPolicyRepository;
    }

    @Transactional(readOnly = true)
    public List<SlaPolicyDto> list() {
        return slaPolicyRepository.findAll().stream()
                .sorted(Comparator.comparing(SlaPolicy::getPriority))
                .map(this::toDto)
                .toList();
    }

    public SlaPolicyDto update(TicketPriority priority, SlaPolicyUpdateRequest request) {
        SlaPolicy policy = slaPolicyRepository.findByPriority(priority)
                .orElseThrow(() -> new ResourceNotFoundException("No SLA policy for priority " + priority));

        if (policy.getVersion() != request.version()) {
            throw new ObjectOptimisticLockingFailureException(SlaPolicy.class, policy.getId());
        }

        policy.setFirstResponseMinutes(request.firstResponseMinutes());
        policy.setResolutionMinutes(request.resolutionMinutes());
        policy.setWarningThresholdPercent(request.warningThresholdPercent());

        return toDto(slaPolicyRepository.saveAndFlush(policy));
    }

    private SlaPolicyDto toDto(SlaPolicy policy) {
        return new SlaPolicyDto(
                policy.getId(),
                policy.getPriority(),
                policy.getFirstResponseMinutes(),
                policy.getResolutionMinutes(),
                policy.getWarningThresholdPercent(),
                policy.getVersion());
    }
}
