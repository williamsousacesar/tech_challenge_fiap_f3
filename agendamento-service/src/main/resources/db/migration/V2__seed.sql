-- Usuários iniciais para desenvolvimento e testes (senhas anotadas no README).
-- As senhas estão gravadas como hash BCrypt (custo 10), nunca em texto puro.
--   medico@hospital.com        / medico123
--   enfermeiro@hospital.com    / enfermeiro123
--   ana.paciente@hospital.com  / paciente123
--   joao.paciente@hospital.com / paciente123

INSERT INTO usuario (nome, email, senha, perfil) VALUES
    ('Dra. Carla Mendes', 'medico@hospital.com',
     '$2a$10$wLSDYdr3GGrMU1Fpewr6k.DYoRH/Nt1aZaC0M2hx0H8iEDVDj/u5K', 'MEDICO'),
    ('Enf. Bruno Lima', 'enfermeiro@hospital.com',
     '$2a$10$zfdREfHq8p3Oje.viJh6h.cpkU4qx683aaIQ3C.6B7T0fJMylggnq', 'ENFERMEIRO'),
    ('Ana Souza', 'ana.paciente@hospital.com',
     '$2a$10$YUJPsO9clCPHOh7oV3nOF.xcgWXbxmWHwSVggRkuaeR7SGe7N2MhS', 'PACIENTE'),
    ('João Pereira', 'joao.paciente@hospital.com',
     '$2a$10$YUJPsO9clCPHOh7oV3nOF.xcgWXbxmWHwSVggRkuaeR7SGe7N2MhS', 'PACIENTE');
