import br.com.digisan.TipoPessoa;
import br.com.digisan.model.Endereco;
import br.com.digisan.model.IndicadorExigibilidade;
import br.com.digisan.model.Municipio;
import br.com.digisan.model.nfse.Nfse;
import br.com.digisan.model.nfse.Prestador;
import br.com.digisan.model.nfse.Servico;
import br.com.digisan.model.nfse.Tomador;
import br.com.digisan.util.JSONUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;

/** Monta e imprime um payload de exemplo, sem chamar a API. */
public class EmissaoNfse {
    public static Nfse montar() {
        Municipio municipio = new Municipio();
        municipio.setCodigoIbge("3550308");
        municipio.setNome("São Paulo");

        Endereco endereco = new Endereco();
        endereco.setUf("SP");
        endereco.setMunicipio(municipio);
        endereco.setLogradouro("Rua de Exemplo");
        endereco.setNumero("100");
        endereco.setBairro("Centro");
        endereco.setCep("01001000");

        Tomador tomador = new Tomador();
        tomador.setNome("Cliente de Exemplo Ltda.");
        tomador.setTipoPessoa(TipoPessoa.JURIDICA);
        tomador.setCpfCnpj("11222333000181");
        tomador.setEmail("financeiro@example.com");
        tomador.setEndereco(endereco);

        Servico servico = new Servico();
        servico.setDescricao("Serviços de desenvolvimento de software");
        servico.setCnae("6201501");
        servico.setCodigoMunicipio("3550308");
        servico.setCodigoMunicipioIncidencia("3550308");
        servico.setItemListaServicoLC116("01.01");
        // Ajuste códigos e valores à atividade, ao prestador e ao município.
        servico.setValorServicos(new BigDecimal("1000.00"));
        servico.setAliquotaIss(new BigDecimal("3.00"));
        servico.setValorIss(new BigDecimal("30.00"));
        servico.setIssRetido(false);
        servico.setIndicadorExigibilidade(IndicadorExigibilidade.EXIGIVEL);

        Nfse nota = new Nfse();
        nota.setIdExterno("pedido-exemplo-001");
        nota.setCompetencia(LocalDate.now());
        nota.setEnviarPorEmail(false);
        nota.setPrestador(new Prestador("12345678000195"));
        nota.setTomador(tomador);
        nota.setServico(servico);
        nota.setInformacoesAdicionais("Exemplo de integração");
        nota.setMetadados(Collections.singletonMap("pedido", "pedido-exemplo-001"));
        return nota;
    }

    public static void main(String[] args) {
        System.out.println(JSONUtils.getAsJson(montar()));
    }
}
