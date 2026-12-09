import '../../css/AvisoCarregamentoDados.css';

export default function AvisoCarregamentoDados({ carregando, mensagem = 'Carregando dados; os valores serão atualizados automaticamente.' }) {
  return <p className="aviso-carregamento-dados" role="status" aria-live="polite">
    {carregando ? mensagem : ''}
  </p>;
}
