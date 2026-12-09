import { readonly, ref } from 'vue'
import type { RouteLocationRaw } from 'vue-router'

/**
 * Avisos flutuantes de confirmação ("Dados atualizados", "Usina cadastrada"), no canto superior
 * direito da área autenticada. Só confirmam operações que o servidor já concluiu; erros continuam
 * nos banners da própria página, perto do que falhou. Com `para`, o texto do aviso vira link (o toast
 * "Pendência resolvida" leva às pendências resolvidas). `info` é o tom azul dos avisos que só
 * informam, sem confirmar uma gravação ("Link de assinatura copiado", "Download iniciado"). `erro`
 * avisa que uma operação falhou ("Meta não excluída"): cor de erro, ícone de X e o prefixo "Erro:"
 * no título, para que a falha não dependa só da cor.
 */
export type TomAviso = 'sucesso' | 'info' | 'erro'

export interface AvisoFlutuante {
  id: number
  titulo: string
  texto?: string
  para?: RouteLocationRaw
  tom: TomAviso
}

const DURACAO_MS = 6000
const avisos = ref<AvisoFlutuante[]>([])
let proximo = 1

export function fecharAviso(id: number) {
  avisos.value = avisos.value.filter((a) => a.id !== id)
}

export function avisar(
  titulo: string,
  texto?: string,
  para?: RouteLocationRaw,
  tom: TomAviso = 'sucesso',
) {
  const id = proximo++
  avisos.value = [...avisos.value, { id, titulo, texto, para, tom }]
  setTimeout(() => fecharAviso(id), DURACAO_MS)
}

export const avisosAtivos = readonly(avisos)
