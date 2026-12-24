INSERT INTO veiculos (id, placa, modelo, setor, setor_id, status, hodometro_inicial)
VALUES
    ('550e8400-e29b-41d4-a716-446655440000', 'ABC-1D23', 'Fiat Strada 1.3', 'Unidade Leste', '33333333-3333-4333-8333-333333333301', 'ATIVO', 42100),
    ('550e8400-e29b-41d4-a716-446655440001', 'XYZ-9K88', 'Renault Duster 1.6', 'Garagem Central', '33333333-3333-4333-8333-333333333302', 'INATIVO', 87450);

INSERT INTO condutores (id, nome, matricula_corporativa, email, validade_cnh, habilitado)
VALUES
    ('22222222-2222-4222-8222-222222222201', 'Maria Silva', 'condutor.ok', 'condutor.ok@frota.local', '2028-10-15', TRUE),
    ('22222222-2222-4222-8222-222222222202', 'Roberto Lima', 'condutor.vencido', 'condutor.vencido@frota.local', '2026-11-15', TRUE),
    ('22222222-2222-4222-8222-222222222203', 'Ana Gestora', 'gestao.frota', 'gestao.frota@frota.local', '2029-05-20', TRUE);
