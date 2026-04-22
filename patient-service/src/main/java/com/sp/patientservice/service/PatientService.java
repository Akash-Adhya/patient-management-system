package com.sp.patientservice.service;


import com.sp.patientservice.dto.PatientRequestDTO;
import com.sp.patientservice.dto.PatientResponseDTO;
import com.sp.patientservice.exception.EmailAlreadyExistsException;
import com.sp.patientservice.exception.PatientNotFoundException;
import com.sp.patientservice.grpc.BillingServiceGrpcClient;
import com.sp.patientservice.kafka.KafkaProducer;
import com.sp.patientservice.mapper.PatientMapper;
import com.sp.patientservice.model.Patient;
import com.sp.patientservice.repository.PatientRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;


@Service
public class PatientService {
    private final PatientRepository patientRepository;
    private final BillingServiceGrpcClient billingServiceGrpcClient;
    private final KafkaProducer kafkaProducer;

    public PatientService(PatientRepository patientRepository, BillingServiceGrpcClient billingServiceGrpcClient, KafkaProducer kafkaProducer) {
        this.patientRepository = patientRepository;
        this.billingServiceGrpcClient = billingServiceGrpcClient;
        this.kafkaProducer = kafkaProducer;
    }

    public List<PatientResponseDTO> getPatients() {
        List<Patient> patients = patientRepository.findAll();

/*
        Same same but different
        patients.stream().map(patient -> PatientMapper.toDTO(patient)).toList();
        List<PatientResponseDTO> dtos = patients.stream().map(PatientMapper::toDTO).toList();
*/
        return patients.stream().map(PatientMapper::toDTO).toList();
    }

    public PatientResponseDTO createPatient(PatientRequestDTO p) {
        if (patientRepository.existsByEmail(p.getEmail())) {
            throw new EmailAlreadyExistsException("A patient with this email already exists" + p.getEmail());
        }

        Patient newPatient = patientRepository.save(PatientMapper.toModel(p));

        billingServiceGrpcClient.createBillingAccount(newPatient.getId().toString(), newPatient.getName(), newPatient.getEmail());

        kafkaProducer.sendEvent(newPatient);

        return PatientMapper.toDTO(newPatient);
    }

    public PatientResponseDTO updatePatient(UUID id, PatientRequestDTO p) {
        Patient patient = patientRepository.findById(id).orElseThrow(() -> new PatientNotFoundException("No patient available with id: " + id));

        if (patientRepository.existsByEmailAndIdNot(p.getEmail(), id)) {
            throw new EmailAlreadyExistsException("A patient with this email already exists" + p.getEmail());
        }

        patient.setName(p.getName());
        patient.setEmail(p.getEmail());
        patient.setAddress(p.getAddress());
        patient.setDateOfBirth(LocalDate.parse(p.getDateOfBirth()));

        Patient updatedPatient = patientRepository.save(patient);
        return PatientMapper.toDTO(updatedPatient);
    }

    public void deletePatient(UUID id) {
        Patient patient = patientRepository.findById(id).orElseThrow(() -> new PatientNotFoundException("No patient available with id: " + id));

        patientRepository.deleteById(id);
    }
}
