<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, nextTick, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { iniciais } from '@/features/atendimento/atendimento-api'
import { chaveSessao, temPermissao, useSessao } from '@/features/auth/auth-api'
import { chaveUsuarios, editarNome, rotuloPerfis } from '@/features/usuarios/usuarios-api'
import { camposDoErro } from '@/shared/api/campos'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import IconeTraco from '@/shared/components/IconeTraco.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  alterarMeuTelefone,
  chavesConfiguracoes,
  enderecoMinhaFoto,
  enviarMinhaFoto,
  formatarTelefone,
  obterMinhaConta,
  removerMinhaFoto,
} from './configuracoes-api'

/**
 * Minha conta (prancha "⚙️ Configurações", quadros 1 a 5 e 9): dados de acesso do usuário da sessão.
 * O nome é editável só por quem tem `usuarios:editar`. Telefone e foto são do próprio usuário, para
 * qualquer perfil (GET/PATCH /usuarios/eu e PUT/DELETE /usuarios/eu/foto); a foto fica no
 * armazenamento de objetos, JPG ou PNG até 2 MB.
 */
const http = useHttpClient()
const queryClient = useQueryClient()
const { data: usuario } = useSessao()

const NOME_MAXIMO = 150

const conta = useQuery({
  queryKey: chavesConfiguracoes.minhaConta,
  queryFn: () => obterMinhaConta(http),
})
const fotoUrl = computed(() =>
  conta.data.value?.temFoto ? enderecoMinhaFoto(conta.data.value) : null,
)

const editandoTelefone = ref(false)
const telefone = ref('')
function editarTelefone() {
  telefone.value = conta.data.value?.telefone ? formatarTelefone(conta.data.value.telefone) : ''
  salvarTelefone.reset()
  editandoTelefone.value = true
}
const salvarTelefone = useMutation({
  mutationFn: () => alterarMeuTelefone(http, telefone.value),
  onSuccess: (dados) => {
    queryClient.setQueryData(chavesConfiguracoes.minhaConta, dados)
    editandoTelefone.value = false
    avisar('Dados atualizados', 'Telefone salvo.')
  },
})
const erroTelefone = computed(() => {
  const erro = salvarTelefone.error.value
  return erro ? (camposDoErro(erro).telefone ?? describeApiError(erro)) : null
})

const seletorFoto = ref<HTMLInputElement | null>(null)
const foto = useMutation({
  mutationFn: (arquivo: File | null) =>
    arquivo
      ? enviarMinhaFoto(http, arquivo)
      : removerMinhaFoto(http).then(() => obterMinhaConta(http)),
  onSuccess: (dados, arquivo) => {
    queryClient.setQueryData(chavesConfiguracoes.minhaConta, dados)
    avisar(
      arquivo ? 'Foto atualizada' : 'Foto removida',
      arquivo ? 'A nova foto já aparece na sua conta.' : 'Voltamos às iniciais.',
    )
  },
})
function escolherFoto(evento: Event) {
  const arquivo = (evento.target as HTMLInputElement).files?.[0]
  if (arquivo) foto.mutate(arquivo)
  ;(evento.target as HTMLInputElement).value = ''
}
const podeEditar = computed(() => temPermissao(usuario.value, 'usuarios:editar'))
const perfil = computed(() =>
  usuario.value?.perfis.length ? rotuloPerfis(usuario.value.perfis) : 'Sem perfil atribuído',
)

const editando = ref(false)
const nome = ref('')
const salvando = ref(false)
const erroCampo = ref<string | null>(null)
const erroApi = ref<string | null>(null)
const campoNome = ref<HTMLInputElement | null>(null)
const botaoEditar = ref<HTMLButtonElement | null>(null)

function editar() {
  nome.value = usuario.value?.nome ?? ''
  erroCampo.value = null
  erroApi.value = null
  editando.value = true
  void nextTick(() => campoNome.value?.focus())
}

function cancelar() {
  editando.value = false
  erroCampo.value = null
  erroApi.value = null
  void nextTick(() => botaoEditar.value?.focus())
}

async function salvar() {
  if (!usuario.value) return
  const valor = nome.value.trim()
  erroCampo.value = valor ? null : 'Informe o nome.'
  if (erroCampo.value) {
    erroApi.value = null
    void nextTick(() => campoNome.value?.focus())
    return
  }
  salvando.value = true
  erroApi.value = null
  try {
    await editarNome(http, usuario.value.id, valor)
    await queryClient.invalidateQueries({ queryKey: chaveSessao })
    void queryClient.invalidateQueries({ queryKey: chaveUsuarios })
    editando.value = false
    avisar('Dados atualizados', 'Nome salvo.')
    void nextTick(() => botaoEditar.value?.focus())
  } catch (error) {
    erroApi.value = describeApiError(error)
  } finally {
    salvando.value = false
  }
}
</script>

<template>
  <template v-if="usuario">
    <AlertaMensagem v-if="erroCampo" tipo="erro" class="banner"
      >Corrija 1 campo para salvar.</AlertaMensagem
    >
    <AlertaMensagem v-else-if="erroApi" tipo="erro" class="banner">
      Não foi possível salvar agora. Seus dados foram mantidos — tente novamente. ({{ erroApi }})
    </AlertaMensagem>

    <section class="painel" aria-labelledby="titulo-conta">
      <div class="topo-painel">
        <div>
          <h2 id="titulo-conta" class="painel__titulo">Minha conta</h2>
          <p class="painel__subtitulo">Seus dados de acesso</p>
        </div>
        <button
          v-if="podeEditar && !editando"
          ref="botaoEditar"
          type="button"
          class="botao-contorno"
          @click="editar"
        >
          <IconeTraco nome="lapis" :tamanho="18" />
          Editar
        </button>
      </div>

      <div class="identidade">
        <img v-if="fotoUrl" :src="fotoUrl" alt="Sua foto" class="avatar-grande avatar-foto" />
        <span v-else class="avatar-grande" aria-hidden="true">{{ iniciais(usuario.nome) }}</span>
        <div>
          <strong class="nome">{{ usuario.nome }}</strong>
          <span class="perfil">{{ perfil }}</span>
          <span class="acoes-foto">
            <button
              type="button"
              class="link"
              :disabled="foto.isPending.value"
              @click="seletorFoto?.click()"
            >
              {{ conta.data.value?.temFoto ? 'Trocar foto' : 'Enviar foto' }}
            </button>
            <button
              v-if="conta.data.value?.temFoto"
              type="button"
              class="link"
              :disabled="foto.isPending.value"
              @click="foto.mutate(null)"
            >
              Remover foto
            </button>
          </span>
          <input
            ref="seletorFoto"
            type="file"
            accept="image/png,image/jpeg"
            class="visualmente-oculto"
            aria-label="Escolher foto (JPG ou PNG, até 2 MB)"
            @change="escolherFoto"
          />
          <p v-if="foto.isError.value" class="ajuda ajuda--erro">
            {{ describeApiError(foto.error.value) }}
          </p>
        </div>
      </div>

      <form v-if="editando" novalidate @submit.prevent="salvar">
        <div class="campo campo-nome">
          <label for="conta-nome">Nome <span class="obrigatorio" aria-hidden="true">*</span></label>
          <input
            id="conta-nome"
            ref="campoNome"
            v-model="nome"
            type="text"
            autocomplete="name"
            :maxlength="NOME_MAXIMO"
            aria-required="true"
            :aria-invalid="!!erroCampo"
            :aria-describedby="erroCampo ? 'conta-nome-erro' : undefined"
          />
          <p v-if="erroCampo" id="conta-nome-erro" class="ajuda ajuda--erro">{{ erroCampo }}</p>
        </div>
        <dl class="linhas">
          <div class="linha">
            <dt>E-mail de acesso</dt>
            <dd>
              <IconeTraco nome="cadeado" :tamanho="13" />
              <span>
                {{ usuario.email }}
                <small>Alterado somente pelo cadastro de acesso</small>
              </span>
            </dd>
          </div>
          <div class="linha">
            <dt>Perfil de acesso</dt>
            <dd>
              <IconeTraco nome="cadeado" :tamanho="13" />
              <span>
                {{ perfil }}
                <small>Você não pode alterar o próprio perfil</small>
              </span>
            </dd>
          </div>
        </dl>
        <div class="acoes acoes--fim">
          <button type="button" class="botao-contorno" :disabled="salvando" @click="cancelar">
            Cancelar
          </button>
          <button type="submit" class="botao-primario" :disabled="salvando">
            <IconeTraco :nome="erroApi ? 'historico' : 'concluir'" :tamanho="18" />
            {{ salvando ? 'Salvando…' : erroApi ? 'Tentar novamente' : 'Salvar alterações' }}
          </button>
        </div>
      </form>

      <dl v-else class="linhas">
        <div class="linha">
          <dt>Nome</dt>
          <dd>{{ usuario.nome }}</dd>
        </div>
        <div class="linha">
          <dt>E-mail de acesso</dt>
          <dd>
            <IconeTraco nome="cadeado" :tamanho="13" />
            <span>
              {{ usuario.email }}
              <small>Alterado somente pelo cadastro de acesso</small>
            </span>
          </dd>
        </div>
        <div class="linha">
          <dt>Telefone</dt>
          <dd>
            <form
              v-if="editandoTelefone"
              class="form-telefone"
              novalidate
              @submit.prevent="salvarTelefone.mutate()"
            >
              <label for="conta-telefone" class="visualmente-oculto">Telefone com DDD</label>
              <input
                id="conta-telefone"
                v-model="telefone"
                type="tel"
                autocomplete="tel"
                maxlength="20"
                placeholder="(67) 99999-0000"
                :aria-invalid="!!erroTelefone"
                :aria-describedby="erroTelefone ? 'conta-telefone-erro' : undefined"
              />
              <button
                type="submit"
                class="botao-primario"
                :disabled="salvarTelefone.isPending.value"
              >
                Salvar
              </button>
              <button type="button" class="botao-contorno" @click="editandoTelefone = false">
                Cancelar
              </button>
              <p v-if="erroTelefone" id="conta-telefone-erro" class="ajuda ajuda--erro">
                {{ erroTelefone }}
              </p>
            </form>
            <span v-else>
              {{ formatarTelefone(conta.data.value?.telefone) }}
              <button type="button" class="link" @click="editarTelefone">
                {{ conta.data.value?.telefone ? 'Alterar' : 'Informar' }}
                <span class="visualmente-oculto"> telefone</span>
              </button>
            </span>
          </dd>
        </div>
        <div class="linha">
          <dt>Perfil de acesso</dt>
          <dd>
            <IconeTraco nome="cadeado" :tamanho="13" />
            <span>
              {{ perfil }}
              <small>Somente leitura — definido por um administrador</small>
            </span>
          </dd>
        </div>
      </dl>
    </section>

    <section class="painel" aria-labelledby="titulo-seguranca">
      <div class="topo-painel">
        <div>
          <h2 id="titulo-seguranca" class="painel__titulo">Segurança</h2>
          <p class="painel__subtitulo">Senha de acesso</p>
        </div>
        <RouterLink :to="{ name: 'alterar-senha' }" class="botao-contorno">
          <IconeTraco nome="chave" :tamanho="18" />
          Alterar senha
        </RouterLink>
      </div>
      <dl class="linhas">
        <div class="linha linha--sem-divisoria">
          <dt>Senha</dt>
          <dd><span aria-label="Senha definida">••••••••••</span></dd>
        </div>
      </dl>
    </section>
  </template>
</template>

<style scoped>
.banner {
  margin: 0 0 16px;
}

.painel {
  padding: 20px 22px 12px;
}

.painel + .painel {
  margin-top: 16px;
}

.topo-painel {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}

.identidade {
  display: flex;
  align-items: center;
  gap: 16px;
  margin: 10px 0 10px;
}

.avatar-grande {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 90px;
  height: 90px;
  border-radius: 999px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 30px;
  font-weight: 500;
}

.avatar-foto {
  object-fit: cover;
}

.acoes-foto {
  display: flex;
  gap: 12px;
  margin-top: 4px;
  font-size: 13px;
}

.form-telefone {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.form-telefone input {
  height: 36px;
}

.nome {
  display: block;
  font-size: 18px;
  font-weight: 600;
}

.perfil {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.linhas {
  margin: 0;
}

.linha {
  display: grid;
  grid-template-columns: 238px minmax(0, 1fr);
  align-items: center;
  min-height: 41px;
  padding: 3px 0;
  border-bottom: 1px solid var(--cor-divisoria);
}

.linha:last-child,
.linha--sem-divisoria {
  border-bottom: none;
}

.linha dt {
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 400;
}

.linha dd {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin: 0;
  font-size: 14px;
  line-height: 20px;
}

.linha dd .icone {
  margin-top: 4px;
  color: var(--cor-texto-3);
}

.linha small {
  display: block;
  color: var(--cor-texto-3);
  font-size: 11px;
  line-height: 14px;
}

.campo-nome {
  max-width: 482px;
  margin-bottom: 8px;
}

.campo-nome input {
  height: 42px;
  border-color: var(--cor-borda);
}

.acoes {
  margin-top: 16px;
}

@media (max-width: 40rem) {
  .linha {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
