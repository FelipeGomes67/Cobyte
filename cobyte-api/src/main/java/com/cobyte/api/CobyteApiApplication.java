package com.cobyte.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import java.time.ZoneId;
import java.util.TimeZone;

@SpringBootApplication
public class CobyteApiApplication {

	public static void main(String[] args) {
		configurarFusoHorario();
		SpringApplication.run(CobyteApiApplication.class, args);
	}

	static void configurarFusoHorario() {
		// As datas operacionais são LocalDateTime, sem offset: todos os cálculos
		// e gravações precisam usar o mesmo fuso, inclusive em servidores UTC.
		TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of("America/Sao_Paulo")));
	}

}
