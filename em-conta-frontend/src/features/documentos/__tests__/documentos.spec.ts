import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { beforeEach, describe, expect, it } from 'vitest'

import { modelosInternos } from '@/features/associados/contratos/novo-contrato.mock'
import { apiFalsa, montarApp, usuarioAtual } from '@/test/api-falsa'
import { jsonResponse } from '@/test/render-with-providers'

import { reiniciarDocumentosDemo } from '../documentos.mock'

const api = () =>
  apiFalsa({ 'GET /api/v1/auth/sessao': () => jsonResponse(usuarioAtual('adm@x.br', [])) })

beforeEach(() => reiniciarDocumentosDemo())

describe('Documentos (DC, DE, PV, OD)', () => {
  it('lista os modelos com a versão disponível (DC-01)', async () => {
    await montarApp(api().fetchFn, '/documentos')

    const linha = (await screen.findByText('Termo de Adesão — Pessoa Física')).closest('tr')!
    expect(within(linha).getByText('v3 disponível')).toBeInTheDocument()
    const exclusao = screen.getByText('Aditivo de exclusão de UC').closest('tr')!
    expect(within(exclusao).getByText('Sem versão disponível')).toBeInTheDocument()
    expect(screen.getByText(/Mostrando 1–5 de 5 modelos/)).toBeInTheDocument()
  })

  it('campo não reconhecido impede disponibilizar (DE-04, OD-07)', async () => {
    await montarApp(api().fetchFn, '/documentos/modelos/5/editar')

    expect(await screen.findByText(/Há 1 campo não reconhecido/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Disponibilizar versão' }))
    expect(await screen.findByText('Não é possível disponibilizar')).toBeInTheDocument()
  })

  it('edita a versão disponível e disponibiliza a nova, que o Novo contrato passa a usar (OD-05, OD-06)', async () => {
    const { router } = await montarApp(api().fetchFn, '/documentos/modelos/1/editar')

    await fireEvent.click(await screen.findByRole('button', { name: 'Editar versão disponível' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Criar rascunho' }))
    expect(await screen.findByText(/Você está editando a v4 \(rascunho\)/)).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Disponibilizar versão' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Disponibilizar' }))

    await waitFor(() => expect(router.currentRoute.value.name).toBe('documentos'))
    expect(await screen.findByText('Versão v4 disponibilizada')).toBeInTheDocument()
    expect(modelosInternos().find((m) => m.valor === 'TERMO_ADESAO')?.versao).toBe(4)
  })

  it('prévia com o documento preenchido e a verificação (PV-02, PV-03)', async () => {
    await montarApp(api().fetchFn, '/documentos/modelos/1/previa')

    await fireEvent.click(await screen.findByRole('radio', { name: 'Documento preenchido' }))
    expect(screen.getByText('Larissa Moreira Santos')).toBeInTheDocument()
    expect(screen.getByText('Todos os campos preenchidos')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('Cenário'), 'ausente')
    expect(await screen.findByText('1 campo sem dado')).toBeInTheDocument()
  })
})
