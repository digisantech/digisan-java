package br.com.digisan.model.nfse;

import com.google.gson.annotations.Expose;

/**
 * Grupo IBS/CBS da reforma tributária (padrão nacional / ABRASF nacional).
 * Os nomes dos campos casam com o DTO da API digisan (NFSeIBSCBSDTO).
 */
public class IBSCBS {
    @Expose
    private String cst;

    @Expose
    private String codigoClassificacaoTributaria;

    @Expose
    private String codigoIndicadorOperacao;

    @Expose
    private String tipoEnteGovernamental;

    public String getCst() {
        return cst;
    }

    public void setCst(String cst) {
        this.cst = cst;
    }

    public String getCodigoClassificacaoTributaria() {
        return codigoClassificacaoTributaria;
    }

    public void setCodigoClassificacaoTributaria(String codigoClassificacaoTributaria) {
        this.codigoClassificacaoTributaria = codigoClassificacaoTributaria;
    }

    public String getCodigoIndicadorOperacao() {
        return codigoIndicadorOperacao;
    }

    public void setCodigoIndicadorOperacao(String codigoIndicadorOperacao) {
        this.codigoIndicadorOperacao = codigoIndicadorOperacao;
    }

    public String getTipoEnteGovernamental() {
        return tipoEnteGovernamental;
    }

    public void setTipoEnteGovernamental(String tipoEnteGovernamental) {
        this.tipoEnteGovernamental = tipoEnteGovernamental;
    }
}
