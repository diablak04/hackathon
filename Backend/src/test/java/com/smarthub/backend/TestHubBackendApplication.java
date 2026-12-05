package com.smarthub.backend;

import org.springframework.boot.SpringApplication;

public class TestHubBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(HubBackendApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
