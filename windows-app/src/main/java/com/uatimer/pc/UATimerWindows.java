package com.uatimer.pc;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

/** UA Timer desktop edition. Keyboard trigger: hold SPACE to arm, release to start, press to stop. */
public final class UATimerWindows {
    private static final Color BG=new Color(8,13,22), PANEL=new Color(17,25,38), PANEL2=new Color(23,34,50), ACCENT=new Color(75,224,193), MUTED=new Color(151,166,184);
    private final JFrame frame=new JFrame("UA Timer V3.1 — PC Edition");
    private final JLabel clock=new JLabel("0.000",SwingConstants.CENTER), status=new JLabel("WAITING",SwingConstants.CENTER), scrambleLabel=new JLabel("",SwingConstants.CENTER), inspectionLabel=new JLabel("Inspection: 15s",SwingConstants.CENTER);
    private final DefaultListModel<Solve> historyModel=new DefaultListModel<>();
    private final JList<Solve> history=new JList<>(historyModel);
    private final java.util.List<Solve> solves=new ArrayList<>();
    private final java.util.List<Long> sessionStarts=new ArrayList<>();
    private final Random random=new Random();
    private final javax.swing.Timer ticker;
    private final java.util.prefs.Preferences prefs=java.util.prefs.Preferences.userNodeForPackage(UATimerWindows.class);
    private int state=0, inspectionSeconds=15; // 0 waiting, 1 inspection, 2 armed, 3 running, 4 stopped
    private boolean spaceHeld=false, flash=true;
    private long inspectionStart,solveStart,elapsed;
    private String scramble="",session="Session 1",cube="Unbranded",puzzle="3x3x3 Cube",penalty="NONE";
    private int scrambleLength=20;
    private JLabel statsSummary;
    private JPanel statsPanel;
    private BufferedImage wallpaper;
    private final KeyEventDispatcher spaceDispatcher=event->{
        if(event.getKeyCode()!=KeyEvent.VK_SPACE)return false;
        if(event.getID()==KeyEvent.KEY_PRESSED){if(!spaceHeld){spaceHeld=true;triggerDown();}return true;}
        if(event.getID()==KeyEvent.KEY_RELEASED){if(spaceHeld){spaceHeld=false;triggerUp();}return true;}
        return true;
    };

    private UATimerWindows(){
        load();
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.setMinimumSize(new Dimension(1040,700));frame.setSize(1280,820);
        frame.getContentPane().setBackground(BG);frame.setLayout(new BorderLayout(10,10));
        JLabel title=new JLabel("UA TIMER  ·  PC EDITION",SwingConstants.LEFT);title.setForeground(ACCENT);title.setFont(new Font("Segoe UI",Font.BOLD,24));title.setBorder(new EmptyBorder(18,22,8,22));frame.add(title,BorderLayout.NORTH);
        JTabbedPane tabs=new JTabbedPane();
        tabs.addTab("Timer",buildTimerTab());
        tabs.addTab("Statistics",buildStatsTab());
        tabs.addTab("CFOP Algorithms",new AlgorithmLibraryPanel());
        tabs.addTab("Sessions",buildSessionsTab());
        tabs.addTab("Settings",buildSettingsTab());
        tabs.setBackground(BG);tabs.setForeground(Color.WHITE);frame.add(tabs,BorderLayout.CENTER);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(spaceDispatcher);
        frame.addWindowListener(new WindowAdapter(){@Override public void windowClosed(WindowEvent e){KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(spaceDispatcher);save();}});
        ticker=new javax.swing.Timer(10,e->refreshClock());ticker.start();
        newScramble();refreshHistory();frame.setLocationRelativeTo(null);frame.setVisible(true);
        frame.addWindowFocusListener(new WindowAdapter(){@Override public void windowLostFocus(WindowEvent e){if(spaceHeld){spaceHeld=false;if(state==2)state=1;updateStatus();}}});
    }

    private JPanel buildTimerTab(){
        JPanel outer=new JPanel(new BorderLayout(12,12));outer.setBackground(BG);outer.setBorder(new EmptyBorder(14,16,16,16));
        JPanel card=new JPanel();card.setBackground(PANEL);card.setBorder(new EmptyBorder(20,24,20,24));card.setLayout(new BoxLayout(card,BoxLayout.Y_AXIS));
        status.setForeground(ACCENT);status.setFont(new Font("Segoe UI",Font.BOLD,18));status.setAlignmentX(.5f);
        clock.setForeground(Color.WHITE);clock.setFont(new Font("Segoe UI",Font.BOLD,92));clock.setAlignmentX(.5f);
        scrambleLabel.setForeground(Color.WHITE);scrambleLabel.setFont(new Font("Consolas",Font.BOLD,19));scrambleLabel.setAlignmentX(.5f);
        inspectionLabel.setForeground(MUTED);inspectionLabel.setAlignmentX(.5f);
        JLabel keyboardHint=new JLabel("Hold SPACE to arm · Release to start · Press SPACE to stop",SwingConstants.CENTER);keyboardHint.setForeground(MUTED);keyboardHint.setAlignmentX(.5f);
        card.add(status);card.add(Box.createVerticalStrut(10));card.add(clock);card.add(inspectionLabel);card.add(Box.createVerticalStrut(12));card.add(scrambleLabel);card.add(Box.createVerticalStrut(18));
        JPanel controls=new JPanel(new FlowLayout(FlowLayout.CENTER,8,4));controls.setOpaque(false);
        controls.add(button("Start inspection",()->beginInspection()));controls.add(button("New scramble",()->newScramble()));controls.add(button("Reset current",()->resetCurrent()));
        card.add(controls);
        JPanel penalties=new JPanel(new FlowLayout(FlowLayout.CENTER,8,4));penalties.setOpaque(false);
        penalties.add(button("OK",()->setPenalty("NONE")));penalties.add(button("+2",()->setPenalty("PLUS2")));penalties.add(button("DNF",()->setPenalty("DNF")));penalties.add(button("DQ",()->setPenalty("DQ")));
        card.add(Box.createVerticalStrut(8));card.add(penalties);card.add(Box.createVerticalStrut(12));card.add(keyboardHint);
        JPanel wrapper=new JPanel(new GridBagLayout());wrapper.setOpaque(false);wrapper.add(card);outer.add(wrapper,BorderLayout.CENTER);
        history.setBackground(PANEL);history.setForeground(Color.WHITE);history.setFont(new Font("Segoe UI",Font.PLAIN,14));history.setCellRenderer(new SolveRenderer());
        JScrollPane list=new JScrollPane(history);list.setPreferredSize(new Dimension(260,100));list.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(new Color(45,60,78)),"Recent solves"));
        JPanel east=new JPanel(new BorderLayout(6,6));east.setOpaque(false);east.add(list,BorderLayout.CENTER);JPanel actions=new JPanel(new GridLayout(0,1,4,4));actions.setOpaque(false);
        actions.add(button("Delete selected",()->deleteSelected()));actions.add(button("Export CSV",()->exportCsv()));east.add(actions,BorderLayout.SOUTH);outer.add(east,BorderLayout.EAST);
        return outer;
    }
    private JPanel buildStatsTab(){
        statsPanel=new JPanel(new BorderLayout(10,10));statsPanel.setBackground(BG);statsPanel.setBorder(new EmptyBorder(18,18,18,18));
        statsSummary=new JLabel("",SwingConstants.CENTER);statsSummary.setForeground(Color.WHITE);statsSummary.setFont(new Font("Segoe UI",Font.BOLD,18));statsPanel.add(statsSummary,BorderLayout.NORTH);
        statsPanel.add(new SolveGraph(),BorderLayout.CENTER);JButton refresh=button("Refresh statistics",this::refreshStats);statsPanel.add(refresh,BorderLayout.SOUTH);refreshStats();return statsPanel;
    }
    private JPanel buildSessionsTab(){
        JPanel p=panel();p.setLayout(new BorderLayout(10,10));DefaultListModel<String> m=new DefaultListModel<>();
        JComboBox<String> sessions=new JComboBox<>(new String[]{"Session 1","Session 2","Session 3","Session 4","Session 5","Session 6","Session 7","Session 8","Session 9","Session 10"});
        sessions.setSelectedItem(session);sessions.addActionListener(e->{session=(String)sessions.getSelectedItem();save();});
        JPanel top=new JPanel(new FlowLayout(FlowLayout.LEFT));top.setOpaque(false);top.add(new JLabel("Active session:"));top.add(sessions);top.add(button("Create next session",()->{int n=1;for(Solve s:solves)try{n=Math.max(n,Integer.parseInt(s.session.replace("Session ",""))+1);}catch(Exception ignored){}session="Session "+n;sessions.addItem(session);sessions.setSelectedItem(session);}));
        p.add(top,BorderLayout.NORTH);JTextArea info=new JTextArea();info.setEditable(false);info.setBackground(PANEL);info.setForeground(Color.WHITE);info.setFont(new Font("Consolas",Font.PLAIN,14));
        Runnable fill=()->{StringBuilder b=new StringBuilder();for(Solve s:solves)if(s.session.equals(session))b.append(s.display()).append("  |  ").append(s.scramble).append("\n");info.setText(b.toString());};sessions.addActionListener(e->fill.run());fill.run();p.add(new JScrollPane(info),BorderLayout.CENTER);return p;
    }
    private JComponent buildSettingsTab(){
        JPanel p=panel();p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));
        JSlider inspection=new JSlider(0,30,inspectionSeconds);inspection.setMajorTickSpacing(5);inspection.setPaintTicks(true);inspection.setPaintLabels(true);
        p.add(settingRow("Inspection seconds",inspection));inspection.addChangeListener(e->{inspectionSeconds=inspection.getValue();inspectionLabel.setText("Inspection: "+inspectionSeconds+"s");save();});
        JComboBox<String> puzzles=new JComboBox<>(new String[]{"2x2x2 Cube","3x3x3 Cube","4x4x4 Cube","5x5x5 Cube","6x6x6 Cube","7x7x7 Cube","Megaminx","Pyraminx","Skewb","Square-1"});puzzles.setSelectedItem(puzzle);puzzles.addActionListener(e->{puzzle=(String)puzzles.getSelectedItem();save();});
        p.add(settingRow("Puzzle",puzzles));
        JComboBox<String> cubes=new JComboBox<>(new String[]{"Unbranded","GAN","MoYu","Moretry","ZCube","Saocube","MGC","QiYi","YJ","DaYan","Other"});cubes.setSelectedItem(cube);cubes.addActionListener(e->{cube=(String)cubes.getSelectedItem();save();});p.add(settingRow("Cube brand",cubes));
        JSlider length=new JSlider(10,40,scrambleLength);length.setMajorTickSpacing(5);length.setPaintTicks(true);length.setPaintLabels(true);length.addChangeListener(e->{scrambleLength=length.getValue();});p.add(settingRow("Scramble length",length));
        p.add(button("Generate new wallpaper",()->chooseWallpaper()));p.add(button("Clear solve history",()->{if(JOptionPane.showConfirmDialog(frame,"Delete all saved solves?","Confirm",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION){solves.clear();save();refreshHistory();refreshStats();}}));
        p.add(button("Restore default UI",()->{frame.setSize(1280,820);frame.setLocationRelativeTo(null);}));
        JLabel note=new JLabel("Spacebar trigger works across app tabs. Wallpaper image is applied to the timer background.");note.setForeground(MUTED);p.add(note);
        return new JScrollPane(p);
    }
    private JPanel panel(){JPanel p=new JPanel();p.setBackground(BG);p.setBorder(new EmptyBorder(16,18,16,18));return p;}
    private JPanel settingRow(String name,JComponent control){JPanel r=new JPanel(new BorderLayout(12,4));r.setOpaque(false);r.setMaximumSize(new Dimension(900,72));JLabel l=new JLabel(name);l.setForeground(Color.WHITE);r.add(l,BorderLayout.WEST);r.add(control,BorderLayout.CENTER);return r;}
    private JButton button(String text,Runnable action){JButton b=new JButton(text);b.setBackground(PANEL2);b.setForeground(Color.WHITE);b.setFocusPainted(false);b.setFont(new Font("Segoe UI",Font.BOLD,13));b.addActionListener(e->action.run());return b;}

    private void triggerDown(){if(state==3){stopSolve();return;}if(state==1){state=2;updateStatus();}}
    private void triggerUp(){if(state==2)startSolve();}
    private void beginInspection(){if(state==1||state==2||state==3)return;inspectionStart=System.nanoTime();state=inspectionSeconds==0?2:1;updateStatus();}
    private void startSolve(){if(state!=1&&state!=2)return;solveStart=System.nanoTime();state=3;penalty="NONE";updateStatus();}
    private void stopSolve(){elapsed=(System.nanoTime()-solveStart)/1_000_000L;Solve s=new Solve(elapsed,System.currentTimeMillis(),penalty,scramble,session,puzzle,cube);solves.add(0,s);state=4;save();refreshHistory();refreshStats();updateStatus();}
    private void setPenalty(String p){penalty=p;Solve s=solves.isEmpty()?null:solves.get(0);if(s!=null&&s.session.equals(session)){s.penalty=p;save();refreshHistory();refreshStats();}}
    private void resetCurrent(){if(state==3||state==1||state==2){state=0;elapsed=0;updateStatus();}else if(state==4){state=0;elapsed=0;penalty="NONE";updateStatus();}}
    private void newScramble(){if(state==3)return;String[] faces={"R","L","U","D","F","B"},suffix={"","'","2"};StringBuilder b=new StringBuilder();String prev="",prevAxis="";
        for(int i=0;i<scrambleLength;i++){String face;String axis;do{face=faces[random.nextInt(6)];axis=(face.equals("R")||face.equals("L"))?"X":(face.equals("U")||face.equals("D"))?"Y":"Z";}while(face.equals(prev)||axis.equals(prevAxis));prev=face;prevAxis=axis;if(i>0)b.append(' ');b.append(face).append(suffix[random.nextInt(3)]);}
        scramble=b.toString();scrambleLabel.setText("<html><div style='text-align:center;width:620px'>"+scramble+"</div></html>");state=0;elapsed=0;updateStatus();}
    private void refreshClock(){if(state==3)clock.setText(format((System.nanoTime()-solveStart)/1_000_000L));else if(state==1){long left=Math.max(0,inspectionSeconds-(System.nanoTime()-inspectionStart)/1_000_000_000L);clock.setText(Long.toString(left));clock.setForeground(left<=10?new Color(255,75,87):Color.WHITE);}else if(state==2)clock.setText("READY");else if(state==4)clock.setText(format(elapsed));else clock.setText("0.000");}
    private void updateStatus(){String[] labels={"WAITING","INSPECTION","READY — RELEASE SPACE","RUNNING — PRESS SPACE TO STOP","STOPPED"};status.setText(labels[state]);refreshClock();}
    private void refreshHistory(){historyModel.clear();for(Solve s:solves)historyModel.addElement(s);}
    private void deleteSelected(){Solve s=history.getSelectedValue();if(s!=null){solves.remove(s);save();refreshHistory();refreshStats();}}
    private void refreshStats(){if(statsSummary==null)return;int n=solves.size();long best=Long.MAX_VALUE,sum=0;int valid=0;for(Solve s:solves)if(!s.penalty.equals("DNF")&&!s.penalty.equals("DQ")){long t=s.millis+(s.penalty.equals("PLUS2")?2000:0);best=Math.min(best,t);sum+=t;valid++;}
        statsSummary.setText("Solves: "+n+"     PB: "+(best==Long.MAX_VALUE?"—":format(best))+"     Mean: "+(valid==0?"—":format(sum/valid))+"     Ao5: "+average(5)+"     Ao12: "+average(12));if(statsPanel!=null)statsPanel.repaint();}
    private String average(int count){if(solves.size()<count)return "—";List<Long> v=new ArrayList<>();for(int i=0;i<count;i++){Solve s=solves.get(i);if(s.penalty.equals("DNF")||s.penalty.equals("DQ"))return "DNF";v.add(s.millis+(s.penalty.equals("PLUS2")?2000:0));}Collections.sort(v);long sum=0;for(int i=1;i<v.size()-1;i++)sum+=v.get(i);return format(sum/(count-2));}
    private String format(long ms){return String.format(Locale.US,"%d:%02d.%03d",ms/60000,(ms/1000)%60,ms%1000);}
    private void exportCsv(){JFileChooser chooser=new JFileChooser();chooser.setSelectedFile(new File("ua-timer-solves.csv"));if(chooser.showSaveDialog(frame)!=JFileChooser.APPROVE_OPTION)return;try(Writer w=new OutputStreamWriter(new FileOutputStream(chooser.getSelectedFile()),StandardCharsets.UTF_8)){w.write("time_ms,penalty,scramble,session,puzzle,cube,timestamp\n");for(Solve s:solves)w.write(s.millis+","+s.penalty+","+csv(s.scramble)+","+csv(s.session)+","+csv(s.puzzle)+","+csv(s.cube)+","+s.when+"\n");}catch(IOException ex){JOptionPane.showMessageDialog(frame,ex.getMessage(),"Export failed",JOptionPane.ERROR_MESSAGE);}}
    private String csv(String s){return "\""+s.replace("\"","\"\"")+"\"";}
    private void chooseWallpaper(){JFileChooser c=new JFileChooser();if(c.showOpenDialog(frame)==JFileChooser.APPROVE_OPTION){try{wallpaper=javax.imageio.ImageIO.read(c.getSelectedFile());frame.repaint();}catch(IOException ex){JOptionPane.showMessageDialog(frame,"Unsupported image.");}}}
    private void load(){inspectionSeconds=prefs.getInt("inspection",15);session=prefs.get("session","Session 1");scrambleLength=prefs.getInt("scrambleLength",20);cube=prefs.get("cube","Unbranded");puzzle=prefs.get("puzzle","3x3x3 Cube");String data=prefs.get("solves","");
        for(String line:data.split("\n")){String[] a=line.split("\t",-1);if(a.length>=7)try{solves.add(new Solve(Long.parseLong(a[0]),Long.parseLong(a[1]),a[2],decode(a[3]),decode(a[4]),decode(a[5]),decode(a[6])));}catch(Exception ignored){}}
    }
    private void save(){prefs.putInt("inspection",inspectionSeconds);prefs.put("session",session);prefs.putInt("scrambleLength",scrambleLength);prefs.put("cube",cube);prefs.put("puzzle",puzzle);StringBuilder b=new StringBuilder();for(Solve s:solves)b.append(s.millis).append('\t').append(s.when).append('\t').append(s.penalty).append('\t').append(encode(s.scramble)).append('\t').append(encode(s.session)).append('\t').append(encode(s.puzzle)).append('\t').append(encode(s.cube)).append('\n');prefs.put("solves",b.toString());}
    private String encode(String s){return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));}private String decode(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
    private final class Solve {long millis,when;String penalty,scramble,session,puzzle,cube;Solve(long m,long w,String p,String sc,String se,String pu,String cu){millis=m;when=w;penalty=p;scramble=sc;session=se;puzzle=pu;cube=cu;}String display(){if(penalty.equals("DNF"))return "DNF";if(penalty.equals("DQ"))return "DQ";return format(millis+(penalty.equals("PLUS2")?2000:0));}public String toString(){return display()+"  ·  "+new SimpleDateFormat("MM-dd HH:mm").format(new Date(when));}}
    private final class SolveRenderer extends DefaultListCellRenderer{@Override public Component getListCellRendererComponent(JList<?> l,Object v,int i,boolean s,boolean f){JLabel c=(JLabel)super.getListCellRendererComponent(l,v,i,s,f);c.setBackground(s?PANEL2:PANEL);c.setForeground(Color.WHITE);return c;}}
    private final class SolveGraph extends JPanel{SolveGraph(){setBackground(PANEL);}protected void paintComponent(Graphics g){super.paintComponent(g);Graphics2D x=(Graphics2D)g.create();x.setColor(new Color(55,70,90));for(int i=1;i<5;i++)x.drawLine(30,getHeight()*i/5,getWidth()-20,getHeight()*i/5);List<Long> v=new ArrayList<>();for(int i=Math.min(29,solves.size()-1);i>=0;i--){Solve s=solves.get(i);if(!s.penalty.equals("DNF")&&!s.penalty.equals("DQ"))v.add(s.millis+(s.penalty.equals("PLUS2")?2000:0));}if(v.size()>1){long min=Collections.min(v),max=Collections.max(v);if(min==max)max++;x.setColor(ACCENT);x.setStroke(new BasicStroke(3));for(int i=1;i<v.size();i++){int x1=30+(getWidth()-55)*(i-1)/(v.size()-1),x2=30+(getWidth()-55)*i/(v.size()-1);int y1=getHeight()-25-(int)((v.get(i-1)-min)*(getHeight()-55)/(double)(max-min)),y2=getHeight()-25-(int)((v.get(i)-min)*(getHeight()-55)/(double)(max-min));x.drawLine(x1,y1,x2,y2);}}else{x.setColor(MUTED);x.drawString("Complete at least two valid solves to see your trend.",30,getHeight()/2);}x.dispose();}}
    private static final class Dummy{}
    public static void main(String[] args){SwingUtilities.invokeLater(UATimerWindows::new);}
}
