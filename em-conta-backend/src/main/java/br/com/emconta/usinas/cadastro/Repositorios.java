package br.com.emconta.usinas.cadastro;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface InstituicaoRepository extends JpaRepository<Instituicao, Long> {

    @Query(
            "select count(i) > 0 from Instituicao i where i.chaveNome = :chave and (:ignorar is null or i.id <> :ignorar)")
    boolean existeComNome(String chave, Long ignorar);

    /** Trava exclusiva: inativação e reativação. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Instituicao i where i.id = :id")
    Optional<Instituicao> comTrava(long id);

    /**
     * Trava compartilhada até o fim da transação: quem liga uma fazenda ou usina à instituição espera uma
     * inativação em andamento, e a inativação espera essa ligação (e então a enxerga).
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select i from Instituicao i where i.id = :id")
    Optional<Instituicao> comTravaCompartilhada(long id);
}

interface FazendaRepository extends JpaRepository<Fazenda, Long> {

    @Query(
            "select f from Fazenda f where f.chaveNome = :chave and (:ignorar is null or f.id <> :ignorar) order by f.id")
    List<Fazenda> comMesmoNome(String chave, Long ignorar);

    long countByInstituicaoId(Long instituicaoId);
}

interface UsinaRepository extends JpaRepository<Usina, Long> {

    @Query("select u from Usina u where u.chaveNome = :chave and (:ignorar is null or u.id <> :ignorar) order by u.id")
    List<Usina> comMesmoNome(String chave, Long ignorar);

    /** Trava a linha da usina: serializa a troca de instituição com a criação de vínculos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usina u where u.id = :id")
    Optional<Usina> comTrava(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usina u where u.fazendaId = :fazendaId order by u.id")
    List<Usina> daFazendaComTrava(long fazendaId);

    /** Usinas sem fazenda ligadas direto à instituição. */
    long countByInstituicaoId(Long instituicaoId);
}

interface VinculoUcRepository extends JpaRepository<VinculoUc, Long> {

    /**
     * Vínculos da UC lidos com trava (SELECT ... FOR UPDATE). A leitura com trava devolve o estado
     * atual, não o instantâneo da transação; por isso as checagens de vigência usam estas linhas.
     * Chamar depois de travar a UC, que é quem serializa as operações.
     */
    @Query(
            value = "select id, usina_id as usinaId, inicio, fim from vinculo_uc_usina where uc_id = :ucId"
                    + " for update",
            nativeQuery = true)
    List<LinhaVinculo> travarDaUc(long ucId);

    interface LinhaVinculo {
        Long getId();

        Long getUsinaId();

        LocalDate getInicio();

        LocalDate getFim();
    }

    @Query(
            "select v from VinculoUc v where v.associadoId = :associadoId order by case when v.fim is null then 0 else 1 end, v.inicio desc, v.id desc")
    List<VinculoUc> doAssociado(long associadoId);

    @Query("select v from VinculoUc v where v.ucId in :ucIds and v.fim is null")
    List<VinculoUc> vigentesDasUcs(List<Long> ucIds);

    /**
     * Vínculos, vigentes ou encerrados, nas usinas. Leitura com trava ({@code FOR SHARE}): enxerga o que já foi
     * gravado, não o instantâneo da transação, e segura novos vínculos dessas usinas até o fim dela. Chamar só
     * com usinas (lista não vazia).
     */
    @Query(value = "select count(*) from vinculo_uc_usina where usina_id in (:usinaIds) for share", nativeQuery = true)
    long contarComTrava(Collection<Long> usinaIds);
}
