package chess.search;

import chess.board.Move;
import chess.board.Piece;
import chess.board.Position;

import java.util.List;

final class MoveOrdering
{
    private static final int MAX_HISTORY = 16_384;

    private final int[][] m_History = new int[Piece.COUNT][64];
    private final int[] m_FirstKiller = new int[Search.MAX_DEPTH];
    private final int[] m_SecondKiller = new int[Search.MAX_DEPTH];

    boolean IsKiller(int move, int ply)
    {
        return move == m_FirstKiller[ply] || move == m_SecondKiller[ply];
    }

    void RecordCutoff(Position position, int move, int ply, int depth)
    {
        if (Score(position, move) != 0)
            return;

        int piece = position.GetPiece(Move.GetFrom(move));
        int to = Move.GetTo(move);
        int bonus = depth * depth;
        // Reduce the bonus as the history score approaches its limit.
        m_History[piece][to] += bonus - m_History[piece][to] * bonus / MAX_HISTORY;

        if (move == m_FirstKiller[ply])
            return;

        m_SecondKiller[ply] = m_FirstKiller[ply];
        m_FirstKiller[ply] = move;
    }

    static void Order(Position position, List<Integer> moves)
    {
        Order(position, moves, Move.NONE);
    }

    static void Order(Position position, List<Integer> moves, int preferredMove)
    {
        Order(position, moves, preferredMove, Move.NONE, Move.NONE, null);
    }

    void Order(Position position, List<Integer> moves, int preferredMove, int ply)
    {
        Order(position, moves, preferredMove, m_FirstKiller[ply], m_SecondKiller[ply], m_History);
    }

    private static void Order(Position position, List<Integer> moves, int preferredMove,
                              int firstKiller, int secondKiller, int[][] history)
    {
        int[] scores = new int[moves.size()];
        for (int i = 0; i < moves.size(); i++)
        {
            int move = moves.get(i);
            int score = move == preferredMove ? Integer.MAX_VALUE : Score(position, move);
            if (score == 0 && history != null)
            {
                if (move == firstKiller)
                    score = 2;
                else if (move == secondKiller)
                    score = 1;
                else
                    score = history[position.GetPiece(Move.GetFrom(move))][Move.GetTo(move)] - MAX_HISTORY;
            }
            scores[i] = score;
        }

        // Stable insertion sort preserves generator order for equally ranked moves.
        for (int i = 1; i < moves.size(); i++)
        {
            int move = moves.get(i);
            int score = scores[i];
            int j = i;
            while (j > 0 && scores[j - 1] < score)
            {
                moves.set(j, moves.get(j - 1));
                scores[j] = scores[j - 1];
                j--;
            }
            moves.set(j, move);
            scores[j] = score;
        }
    }

    private static int Score(Position position, int move)
    {
        int type = Move.GetType(move);
        int victim = type == Move.EN_PASSANT ? Piece.WHITE_PAWN : position.GetPiece(Move.GetTo(move));
        int score = 0;
        if (victim != Piece.NONE)
        {
            int attacker = position.GetPiece(Move.GetFrom(move)) % 6;
            score = 100 + 6 * (victim % 6) - attacker;
        }
        if (type >= Move.PROMOTE_KNIGHT && type <= Move.PROMOTE_QUEEN)
            score += 200 + type - Move.PROMOTE_KNIGHT;
        return score;
    }
}
