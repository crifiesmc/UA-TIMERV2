package com.uatimer.pc;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;

/** Desktop port of the Android F2L/OLL/PLL library, including search and notation quiz. */
final class AlgorithmLibraryPanel extends JPanel {
    private static final Color BG = new Color(8,13,22), PANEL = new Color(17,25,38);
    private final List<Entry> entries = new ArrayList<>();
    private final Set<String> favorites = new HashSet<>();
    private final DefaultListModel<Entry> model = new DefaultListModel<>();
    private final JList<Entry> list = new JList<>(model);
    private final JTextArea detail = new JTextArea();
    private final JTextField search = new JTextField();
    private final JComboBox<String> category = new JComboBox<>(new String[]{"All","F2L","OLL","PLL","Favorites"});
    private final JLabel count = new JLabel("119 algorithms");
    private final Random random = new Random();

    AlgorithmLibraryPanel() {
        setLayout(new BorderLayout(10,10)); setBackground(BG);
        setBorder(new EmptyBorder(14,14,14,14));
        load();
        JPanel top = new JPanel(new BorderLayout(8,8)); top.setBackground(BG);
        search.setToolTipText("Search algorithm names or move notation");
        category.setSelectedItem("All");
        top.add(search,BorderLayout.CENTER); top.add(category,BorderLayout.WEST);
        JButton quiz = new JButton("Notation Quiz"); top.add(quiz,BorderLayout.EAST);
        add(top,BorderLayout.NORTH);

        list.setBackground(PANEL); list.setForeground(Color.WHITE);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFont(new Font("Segoe UI",Font.PLAIN,14));
        JScrollPane left = new JScrollPane(list); left.setPreferredSize(new Dimension(340,400));
        detail.setEditable(false); detail.setLineWrap(true); detail.setWrapStyleWord(true);
        detail.setBackground(PANEL); detail.setForeground(Color.WHITE);
        detail.setFont(new Font("Consolas",Font.PLAIN,18)); detail.setBorder(new EmptyBorder(18,18,18,18));
        JButton favorite = new JButton("Toggle favorite");
        JPanel right = new JPanel(new BorderLayout(8,8)); right.setBackground(BG);
        right.add(new JScrollPane(detail),BorderLayout.CENTER); right.add(favorite,BorderLayout.SOUTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,left,right); split.setResizeWeight(.38);
        add(split,BorderLayout.CENTER);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT)); bottom.setBackground(BG);
        count.setForeground(new Color(151,166,184)); bottom.add(count); add(bottom,BorderLayout.SOUTH);

        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void insertUpdate(javax.swing.event.DocumentEvent e){filter();}
            public void removeUpdate(javax.swing.event.DocumentEvent e){filter();}
            public void changedUpdate(javax.swing.event.DocumentEvent e){filter();}
        });
        category.addActionListener(e->filter());
        list.addListSelectionListener(e->{if(!e.getValueIsAdjusting()) showSelected();});
        favorite.addActionListener(e->{Entry x=list.getSelectedValue();if(x!=null){if(!favorites.add(x.key()))favorites.remove(x.key());showSelected();filter();}});
        quiz.addActionListener(e->startQuiz());
        filter();
    }

    private void load(){
        try(InputStream in=getClass().getResourceAsStream("/algorithms.csv")){
            if(in==null) throw new FileNotFoundException("algorithms.csv resource missing");
            try(BufferedReader r=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
                String line; while((line=r.readLine())!=null){
                    String[] p=line.split("\\|",-1);
                    if(p.length>=5) entries.add(new Entry(p[0],p[1],p[2],p[3],p[4]));
                }
            }
        }catch(Exception ex){JOptionPane.showMessageDialog(this,"Could not load CFOP library: "+ex.getMessage(),"Library error",JOptionPane.ERROR_MESSAGE);}
    }
    private void filter(){
        String q=search.getText().trim().toLowerCase(Locale.ROOT), c=(String)category.getSelectedItem();
        model.clear();
        for(Entry a:entries){
            if(!"All".equals(c)&&!"Favorites".equals(c)&&!a.type.equals(c))continue;
            if("Favorites".equals(c)&&!favorites.contains(a.key()))continue;
            String hay=(a.type+" "+a.id+" "+a.name+" "+a.moves+" "+a.alt).toLowerCase(Locale.ROOT);
            if(hay.contains(q))model.addElement(a);
        }
        count.setText(model.size()+" / "+entries.size()+" algorithms");
        if(!model.isEmpty())list.setSelectedIndex(0);else detail.setText("No matching algorithms.");
    }
    private void showSelected(){
        Entry a=list.getSelectedValue(); if(a==null)return;
        detail.setText(a.type+"  ·  "+a.id+"\n"+a.name+"\n\nMAIN ALGORITHM\n"+a.moves+
                "\n\nALTERNATE\n"+a.alt+"\n\n"+(favorites.contains(a.key())?"★ Favorite":"☆ Not favorited"));
        detail.setCaretPosition(0);
    }
    private void startQuiz(){
        if(entries.isEmpty())return;
        Entry target=entries.get(random.nextInt(entries.size()));
        String answer=JOptionPane.showInputDialog(this,"Which move notation matches this case?\n"+target.name+
                "\n\nType the algorithm (spaces included):","CFOP Notation Quiz",JOptionPane.QUESTION_MESSAGE);
        if(answer==null)return;
        boolean correct=normalize(answer).equals(normalize(target.moves))||normalize(answer).equals(normalize(target.alt));
        JOptionPane.showMessageDialog(this,correct?"Correct!":"Not quite. Correct notation:\n"+target.moves,
                "Quiz result",correct?JOptionPane.INFORMATION_MESSAGE:JOptionPane.WARNING_MESSAGE);
    }
    private String normalize(String s){return s.trim().replaceAll("\\s+"," ").toUpperCase(Locale.ROOT);}
    private static final class Entry{
        final String type,id,name,moves,alt;
        Entry(String t,String i,String n,String m,String a){type=t;id=i;name=n;moves=m;alt=a;}
        String key(){return type+":"+id;}
        public String toString(){return type+" "+id+"  ·  "+name;}
    }
}
