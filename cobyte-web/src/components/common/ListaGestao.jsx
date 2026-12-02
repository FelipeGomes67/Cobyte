import EstadoConteudo from './EstadoConteudo';

export default function ListaGestao({ estado, page, onPage, nome, children }) {
  return <section className="panel gestao-lista" aria-label={nome} aria-busy={estado.carregando}>
    {estado.carregando ? <EstadoConteudo tipo="carregando" mensagem={'Carregando ' + nome.toLowerCase() + '...'} />
      : estado.erro ? <EstadoConteudo tipo="erro" mensagem={estado.erro} onTentar={estado.tentar} />
      : <>
        {estado.dados.content.length ? children : <EstadoConteudo mensagem="Nenhum registro encontrado para os filtros selecionados." />}
        <footer className="gestao-paginacao"><span>{estado.dados.totalElements} registros</span>
          <nav aria-label={'Paginação de ' + nome.toLowerCase()}>
            <button type="button" disabled={page === 0} onClick={() => onPage(page - 1)}>Anterior</button>
            <span>{page + 1} de {Math.max(1, estado.dados.totalPages)}</span>
            <button type="button" disabled={page + 1 >= estado.dados.totalPages} onClick={() => onPage(page + 1)}>Próxima</button>
          </nav>
        </footer>
      </>}
  </section>;
}
