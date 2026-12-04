import { useEffect, useRef } from 'react';
import { useToast } from '../../hooks/useToast';
import { observarTriagens, avisoDasTriagens } from '../../utils/avisosTriagem';

export default function AvisosTriagem({ usuario, dados }) {
  const notificar = useToast();
  const memoria = useRef(null);
  const chave = ['cobyte-triagens-vistas', usuario?.id, usuario?.perfil, usuario?.empresaId].join(':');
  useEffect(() => {
    if (usuario?.perfil !== 'CLIENTE' || dados.carregando || dados.erro) return;
    if (memoria.current?.chave !== chave) {
      let estado;
      try { estado = JSON.parse(sessionStorage.getItem(chave)); } catch { /* Armazenamento opcional. */ }
      memoria.current = { chave, estado };
    }
    const itens = dados.content.filter(n => String(n.usuarioId) === String(usuario.id));
    const resultado = observarTriagens(memoria.current.estado, itens);
    memoria.current.estado = resultado.estado;
    try { sessionStorage.setItem(chave, JSON.stringify(resultado.estado)); } catch { /* A memória evita repetição enquanto a aplicação está aberta. */ }
    const aviso = avisoDasTriagens(resultado.novas);
    if (aviso) notificar(aviso);
  }, [chave, usuario?.id, usuario?.perfil, dados.carregando, dados.erro, dados.content, notificar]);
  return null;
}
