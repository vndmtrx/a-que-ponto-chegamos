package io.github.vndmtrx.frota;

import org.springframework.boot.SpringApplication;

public class TestFrotaLedgerApplication {

	public static void main(String[] args) {
		SpringApplication.from(FrotaLedgerApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
