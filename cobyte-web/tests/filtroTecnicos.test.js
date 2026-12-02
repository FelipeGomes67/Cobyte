import test from 'node:test';
import assert from 'node:assert/strict';
import { correspondeTecnico, opcoesTecnicos, SEM_RESPONSAVEL } from '../src/utils/filtroTecnicos.js';

test('filtro inclui responsável e todos os técnicos, sem repetir o principal', () => {
  const chamado = { responsavelId: 1, responsavel: 'Ana', tecnicos: [{ id: 1, nome: 'Ana' }, { id: 2, nome: 'Bruno' }] };
  assert.deepEqual(opcoesTecnicos([chamado]), [{ valor: 'id:1', nome: 'Ana' }, { valor: 'id:2', nome: 'Bruno' }]);
  assert.equal(correspondeTecnico(chamado, 'id:2'), true);
  assert.equal(correspondeTecnico(chamado, 'id:3'), false);
  assert.equal(correspondeTecnico(chamado, ''), true);
});

test('técnicos com o mesmo nome são filtrados separadamente pelo ID', () => {
  const a = { responsavelId: 1, responsavel: 'Ana' };
  const b = { responsavelId: 2, responsavel: 'Ana' };
  assert.deepEqual(opcoesTecnicos([a, b]), [{ valor: 'id:1', nome: 'Ana (#1)' }, { valor: 'id:2', nome: 'Ana (#2)' }]);
  assert.equal(correspondeTecnico(a, 'id:1'), true);
  assert.equal(correspondeTecnico(b, 'id:1'), false);
});

test('opções acompanham os dados novos e mantêm seleção por ID após renomear técnico', () => {
  const antes = [{ responsavelId: 1, responsavel: 'Nome anterior' }];
  const depois = [{ responsavelId: 1, responsavel: 'Nome atualizado' }, { tecnicos: [{ id: 3, nome: 'Novo técnico' }] }];
  assert.equal(opcoesTecnicos(antes).length, 1);
  assert.deepEqual(opcoesTecnicos(depois), [{ valor: 'id:1', nome: 'Nome atualizado' }, { valor: 'id:3', nome: 'Novo técnico' }]);
  assert.equal(correspondeTecnico(depois[0], 'id:1'), true);
  assert.deepEqual(opcoesTecnicos([]), []);
  assert.equal(antes[0].responsavel, 'Nome anterior');
});

test('sem responsável não inclui chamados com participante mesmo sem responsável principal', () => {
  const sem = { responsavel: null, tecnicos: [] };
  const com = { responsavel: null, tecnicos: [{ id: 2, nome: 'Bruno' }] };
  assert.deepEqual(opcoesTecnicos([sem, com]), [{ valor: 'id:2', nome: 'Bruno' }, { valor: SEM_RESPONSAVEL, nome: 'Sem responsável' }]);
  assert.equal(correspondeTecnico(sem, SEM_RESPONSAVEL), true);
  assert.equal(correspondeTecnico(com, SEM_RESPONSAVEL), false);
  assert.equal(correspondeTecnico(sem, '—'), true);
});

test('preserva compatibilidade com registros e filtros antigos por nome', () => {
  for (const chamado of [{ responsavel: 'Ana' }, { responsavel: { id: 1, nome: 'Ana' } }, { assigneeName: 'Ana' }]) {
    assert.equal(correspondeTecnico(chamado, 'Ana'), true);
  }
  assert.deepEqual(opcoesTecnicos([{ responsavel: 'Ana' }]), [{ valor: 'nome:Ana', nome: 'Ana' }]);
  assert.equal(correspondeTecnico({ responsavel: 'Ana' }, 'nome:Ana'), true);
  assert.equal(correspondeTecnico({ responsavel: 'Não atribuído', tecnicos: [null, 'inválido'] }, SEM_RESPONSAVEL), true);
});
